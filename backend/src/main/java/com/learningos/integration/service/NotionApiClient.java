package com.learningos.integration.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningos.common.web.ConflictException;
import com.learningos.integration.vo.NotionPagePreviewResponse;
import com.learningos.integration.vo.NotionPageSummaryResponse;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight, SSRF-hardened Notion REST API client.
 * Hardcodes {@code https://api.notion.com/v1} as the only production host, enforces <= 8s timeout,
 * caps responses at 256 KB, and strictly validates Notion URLs before extracting page IDs.
 */
@Component
public class NotionApiClient {

    public static final String DEFAULT_BASE_URL = "https://api.notion.com/v1";
    private static final String NOTION_VERSION = "2022-06-28";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(8);
    private static final int MAX_RESPONSE_BYTES = 256 * 1024;
    private static final int PREVIEW_BLOCK_LIMIT = 50;
    private static final int MAX_RICH_TEXT_CHUNK = 1800;

    private static final Pattern HEX_32_SUFFIX = Pattern.compile("([0-9a-fA-F]{32})$");
    private static final Pattern UUID_36_SUFFIX = Pattern.compile(
            "([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})$"
    );
    private static final Pattern PURE_HEX_32 = Pattern.compile("^[0-9a-fA-F]{32}$");
    private static final Pattern PURE_UUID_36 = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
    );

    public record CreatedNotionPage(String pageId, String pageUrl) {
    }

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private volatile String baseUrl;

    public NotionApiClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        this.baseUrl = DEFAULT_BASE_URL;
    }

    /**
     * Test-only hook allowing integration tests to bind a local JDK {@code HttpServer}.
     * Rejects any host other than localhost/127.0.0.1 or the canonical Notion API URL.
     */
    public void overrideBaseUrlForTest(String testBaseUrl) {
        if (testBaseUrl == null || testBaseUrl.isBlank()) {
            this.baseUrl = DEFAULT_BASE_URL;
            return;
        }
        String normalized = testBaseUrl.endsWith("/")
                ? testBaseUrl.substring(0, testBaseUrl.length() - 1)
                : testBaseUrl;
        if (DEFAULT_BASE_URL.equals(normalized)
                || normalized.startsWith("http://127.0.0.1:")
                || normalized.startsWith("http://localhost:")) {
            this.baseUrl = normalized;
            return;
        }
        throw new IllegalArgumentException("Unsupported Notion baseUrl override");
    }

    /**
     * Strictly validates that {@code rawUrl} is an {@code https://} URL on {@code notion.so} or {@code *.notion.site}
     * and extracts its canonical hyphenated 36-char page UUID.
     */
    public static String extractPageIdFromNotionUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalArgumentException("Notion URL must not be blank");
        }
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid Notion URL");
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || !"https".equalsIgnoreCase(scheme) || host == null) {
            throw new IllegalArgumentException("Only https://notion.so and https://*.notion.site URLs are supported");
        }
        String lowerHost = host.toLowerCase(Locale.ROOT);
        boolean allowedHost = "notion.so".equals(lowerHost)
                || lowerHost.endsWith(".notion.so")
                || lowerHost.endsWith(".notion.site");
        if (!allowedHost) {
            throw new IllegalArgumentException("Only https://notion.so and https://*.notion.site URLs are supported");
        }

        // 1. Check ?p=<32-hex> query parameter (Notion database peek links)
        String query = uri.getRawQuery();
        if (query != null && !query.isBlank()) {
            for (String pair : query.split("&")) {
                int eq = pair.indexOf('=');
                if (eq > 0 && "p".equals(pair.substring(0, eq))) {
                    String candidate = pair.substring(eq + 1);
                    String parsed = tryNormalizeHexOrUuid(candidate);
                    if (parsed != null) {
                        return parsed;
                    }
                }
            }
        }

        // 2. Check last non-empty path segment
        String path = uri.getPath();
        if (path != null && !path.isBlank()) {
            String[] segments = path.split("/");
            for (int i = segments.length - 1; i >= 0; i--) {
                String seg = segments[i].trim();
                if (seg.isEmpty()) {
                    continue;
                }
                Matcher uuidMatcher = UUID_36_SUFFIX.matcher(seg);
                if (uuidMatcher.find()) {
                    return uuidMatcher.group(1).toLowerCase(Locale.ROOT);
                }
                Matcher hexMatcher = HEX_32_SUFFIX.matcher(seg);
                if (hexMatcher.find()) {
                    return format32HexAsUuid(hexMatcher.group(1));
                }
            }
        }
        throw new IllegalArgumentException("Could not extract a valid Notion page ID from URL");
    }

    /**
     * Accepts either a Notion page URL or a raw 32-hex / 36-char UUID page ID.
     */
    public static String normalizePageId(String rawPageIdOrUrl) {
        if (rawPageIdOrUrl == null || rawPageIdOrUrl.isBlank()) {
            throw new IllegalArgumentException("Notion page ID must not be blank");
        }
        String trimmed = rawPageIdOrUrl.trim();
        if (trimmed.contains("://")) {
            return extractPageIdFromNotionUrl(trimmed);
        }
        String normalized = tryNormalizeHexOrUuid(trimmed);
        if (normalized == null) {
            throw new IllegalArgumentException("Invalid Notion page ID format");
        }
        return normalized;
    }

    public String verifyConnection(String token) {
        JsonNode response = sendRequest("GET", "/users/me", token, null);
        String workspaceName = response.path("bot").path("workspace_name").asText(null);
        if (workspaceName != null && !workspaceName.isBlank()) {
            return workspaceName.trim();
        }
        String name = response.path("name").asText(null);
        return name != null && !name.isBlank() ? name.trim() : null;
    }

    public List<NotionPageSummaryResponse> searchPages(String token, String query, int pageSize) {
        Map<String, Object> body = new LinkedHashMap<>();
        if (query != null && !query.isBlank()) {
            body.put("query", query.trim());
        }
        body.put("filter", Map.of("property", "object", "value", "page"));
        body.put("page_size", Math.max(1, Math.min(pageSize, 50)));

        JsonNode root = sendRequest("POST", "/search", token, body);
        List<NotionPageSummaryResponse> pages = new ArrayList<>();
        JsonNode results = root.path("results");
        if (results.isArray()) {
            for (JsonNode item : results) {
                String id = item.path("id").asText("");
                String url = item.path("url").asText("");
                String lastEdited = item.path("last_edited_time").asText(null);
                String title = extractPageTitle(item);
                if (!id.isBlank()) {
                    pages.add(new NotionPageSummaryResponse(id, title, url, lastEdited));
                }
            }
        }
        return pages;
    }

    public NotionPagePreviewResponse fetchPagePreview(
            String token,
            UUID resourceId,
            String pageId,
            String fallbackUrl
    ) {
        JsonNode pageJson = sendRequest("GET", "/pages/" + pageId, token, null);
        String title = extractPageTitle(pageJson);
        String pageUrl = pageJson.path("url").asText("");
        if (pageUrl.isBlank()) {
            pageUrl = fallbackUrl;
        }

        JsonNode blocksJson = sendRequest(
                "GET", "/blocks/" + pageId + "/children?page_size=" + PREVIEW_BLOCK_LIMIT, token, null);
        boolean truncated = blocksJson.path("has_more").asBoolean(false);
        String markdown = renderBlocksToMarkdown(blocksJson.path("results"));

        return new NotionPagePreviewResponse(
                resourceId,
                pageId,
                title,
                pageUrl,
                markdown,
                truncated,
                Instant.now()
        );
    }

    public CreatedNotionPage createArchivePage(
            String token,
            String parentPageId,
            String title,
            List<Map<String, Object>> childrenBlocks
    ) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("parent", Map.of("page_id", parentPageId));
        body.put("properties", Map.of(
                "title", Map.of(
                        "title", List.of(Map.of("text", Map.of("content", truncateText(title, 200))))
                )
        ));
        if (childrenBlocks != null && !childrenBlocks.isEmpty()) {
            body.put("children", childrenBlocks.size() > 90 ? childrenBlocks.subList(0, 90) : childrenBlocks);
        }

        JsonNode created = sendRequest("POST", "/pages", token, body);
        String pageId = created.path("id").asText("");
        String pageUrl = created.path("url").asText("");
        if (pageId.isBlank() || pageUrl.isBlank()) {
            throw new ConflictException("Notion API returned an incomplete page creation response");
        }
        return new CreatedNotionPage(pageId, pageUrl);
    }

    public static Map<String, Object> heading2Block(String text) {
        return Map.of(
                "object", "block",
                "type", "heading_2",
                "heading_2", Map.of("rich_text", richText(text))
        );
    }

    public static Map<String, Object> paragraphBlock(String text) {
        return Map.of(
                "object", "block",
                "type", "paragraph",
                "paragraph", Map.of("rich_text", richText(text))
        );
    }

    public static Map<String, Object> bulletBlock(String text) {
        return Map.of(
                "object", "block",
                "type", "bulleted_list_item",
                "bulleted_list_item", Map.of("rich_text", richText(text))
        );
    }

    private static List<Map<String, Object>> richText(String text) {
        String safe = truncateText(text == null ? "" : text, MAX_RICH_TEXT_CHUNK);
        return List.of(Map.of(
                "type", "text",
                "text", Map.of("content", safe)
        ));
    }

    private JsonNode sendRequest(String method, String path, String token, Object payload) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + path))
                    .timeout(REQUEST_TIMEOUT)
                    .header("Authorization", "Bearer " + token)
                    .header("Notion-Version", NOTION_VERSION)
                    .header("Accept", "application/json");
            if (payload != null) {
                String json = objectMapper.writeValueAsString(payload);
                builder.header("Content-Type", "application/json");
                builder.method(method, HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
            } else {
                builder.method(method, HttpRequest.BodyPublishers.noBody());
            }

            HttpResponse<InputStream> response = httpClient.send(
                    builder.build(), HttpResponse.BodyHandlers.ofInputStream());
            byte[] bytes = readBounded(response.body(), MAX_RESPONSE_BYTES);
            int status = response.statusCode();
            if (status < 200 || status >= 300) {
                String errMsg = extractNotionErrorMessage(bytes, status);
                throw new ConflictException("Notion API error (" + status + "): " + errMsg);
            }
            return objectMapper.readTree(bytes);
        } catch (ConflictException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ConflictException("Notion API request was interrupted");
        } catch (IOException ex) {
            throw new ConflictException("Failed to communicate with Notion API: " + ex.getMessage());
        }
    }

    private byte[] readBounded(InputStream in, int maxBytes) throws IOException {
        try (InputStream stream = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int total = 0;
            int read;
            while ((read = stream.read(buf)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new ConflictException("Notion API response exceeded 256 KB safety limit");
                }
                out.write(buf, 0, read);
            }
            return out.toByteArray();
        }
    }

    private String extractNotionErrorMessage(byte[] bytes, int status) {
        try {
            JsonNode err = objectMapper.readTree(bytes);
            String msg = err.path("message").asText(null);
            if (msg != null && !msg.isBlank()) {
                return truncateText(msg, 200);
            }
        } catch (Exception ignored) {
            // fallback to HTTP status
        }
        return "HTTP " + status;
    }

    private static String extractPageTitle(JsonNode pageNode) {
        JsonNode props = pageNode.path("properties");
        if (props.isObject()) {
            var fields = props.fields();
            while (fields.hasNext()) {
                var entry = fields.next();
                JsonNode prop = entry.getValue();
                if ("title".equals(prop.path("type").asText()) && prop.path("title").isArray()) {
                    String text = extractPlainText(prop.path("title"));
                    if (!text.isBlank()) {
                        return text;
                    }
                }
            }
        }
        return "Untitled Notion Page";
    }

    private static String renderBlocksToMarkdown(JsonNode results) {
        if (results == null || !results.isArray()) {
            return "";
        }
        List<String> lines = new ArrayList<>();
        for (JsonNode block : results) {
            String type = block.path("type").asText("");
            JsonNode body = block.path(type);
            String text = extractPlainText(body.path("rich_text"));
            switch (type) {
                case "heading_1" -> {
                    if (!text.isBlank()) lines.add("# " + text);
                }
                case "heading_2" -> {
                    if (!text.isBlank()) lines.add("## " + text);
                }
                case "heading_3" -> {
                    if (!text.isBlank()) lines.add("### " + text);
                }
                case "bulleted_list_item" -> {
                    if (!text.isBlank()) lines.add("- " + text);
                }
                case "numbered_list_item" -> {
                    if (!text.isBlank()) lines.add("1. " + text);
                }
                case "to_do" -> {
                    if (!text.isBlank()) {
                        boolean checked = body.path("checked").asBoolean(false);
                        lines.add((checked ? "- [x] " : "- [ ] ") + text);
                    }
                }
                case "quote" -> {
                    if (!text.isBlank()) lines.add("> " + text);
                }
                case "callout" -> {
                    if (!text.isBlank()) lines.add("> " + text);
                }
                case "code" -> {
                    if (!text.isBlank()) {
                        String lang = body.path("language").asText("");
                        lines.add("```" + lang + "\n" + text + "\n```");
                    }
                }
                case "divider" -> lines.add("---");
                case "paragraph" -> {
                    if (!text.isBlank()) lines.add(text);
                }
                default -> {
                    if (!text.isBlank()) lines.add(text);
                }
            }
        }
        return String.join("\n\n", lines);
    }

    private static String extractPlainText(JsonNode richTextArray) {
        if (richTextArray == null || !richTextArray.isArray()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (JsonNode item : richTextArray) {
            String plain = item.path("plain_text").asText("");
            if (plain.isEmpty()) {
                plain = item.path("text").path("content").asText("");
            }
            sb.append(plain);
        }
        return sb.toString().trim();
    }

    private static String tryNormalizeHexOrUuid(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (PURE_UUID_36.matcher(trimmed).matches()) {
            return trimmed.toLowerCase(Locale.ROOT);
        }
        if (PURE_HEX_32.matcher(trimmed).matches()) {
            return format32HexAsUuid(trimmed);
        }
        return null;
    }

    private static String format32HexAsUuid(String hex32) {
        String lower = hex32.toLowerCase(Locale.ROOT);
        return lower.substring(0, 8) + "-"
                + lower.substring(8, 12) + "-"
                + lower.substring(12, 16) + "-"
                + lower.substring(16, 20) + "-"
                + lower.substring(20, 32);
    }

    private static String truncateText(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        return text.length() <= maxLen ? text : text.substring(0, maxLen);
    }
}
