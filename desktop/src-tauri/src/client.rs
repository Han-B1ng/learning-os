use crate::config::{canonical_origin, normalize_server_url};
use crate::parser::KnowledgeNodeSummary;
use reqwest::{Client, RequestBuilder};
use serde::{Deserialize, Serialize};
use std::sync::Mutex;
use std::time::Duration;

const DESKTOP_USER_AGENT: &str = concat!("LearningOS-Desktop/", env!("CARGO_PKG_VERSION"));
const GITHUB_LATEST_RELEASE_URL: &str =
    "https://api.github.com/repos/Han-B1ng/learning-os/releases/latest";
const GITHUB_RELEASES_FALLBACK_URL: &str =
    "https://github.com/Han-B1ng/learning-os/releases/latest";

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct HealthStatus {
    pub online: bool,
    pub status: String,
    pub database: Option<String>,
    pub service: Option<String>,
    pub error: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SessionUser {
    pub id: Option<String>,
    pub email: Option<String>,
    pub display_name: Option<String>,
    pub system_role: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SessionState {
    pub authenticated: bool,
    pub auth_required: bool,
    pub registration_mode: Option<String>,
    pub current_session_id: Option<String>,
    pub user: Option<SessionUser>,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
struct AuthTokenResponse {
    session: SessionState,
    access_token: String,
    refresh_token: String,
}

#[derive(Debug, Clone)]
struct AuthTokens {
    origin: String,
    access_token: String,
    refresh_token: String,
}

struct OriginSession {
    origin: String,
    http: Client,
    tokens: Option<AuthTokens>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct WorkspaceSummary {
    pub id: String,
    pub name: String,
    pub icon: Option<String>,
    pub issue_prefix: Option<String>,
    #[serde(default)]
    pub team_id: Option<String>,
    #[serde(default)]
    pub team_name: Option<String>,
    #[serde(default)]
    pub my_role: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct KnowledgeSearchHit {
    #[serde(rename = "type")]
    pub hit_type: String,
    pub id: String,
    #[serde(default)]
    pub node_id: Option<String>,
    #[serde(default)]
    pub task_id: Option<String>,
    pub label: String,
    #[serde(default)]
    pub identifier: Option<String>,
    #[serde(default)]
    pub node_path: String,
    #[serde(default)]
    pub snippet: String,
    #[serde(default)]
    pub url: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct ReleaseUpdateInfo {
    pub current_version: String,
    pub latest_version: String,
    pub release_url: String,
}

#[derive(Debug, Clone, Deserialize)]
struct GithubLatestReleaseBody {
    tag_name: Option<String>,
    html_url: Option<String>,
    #[serde(default)]
    draft: bool,
    #[serde(default)]
    prerelease: bool,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct KnowledgeTreeNode {
    pub id: String,
    pub name: String,
    pub parent_id: Option<String>,
    #[serde(default)]
    pub children: Vec<KnowledgeTreeNode>,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
struct CreateInboxTaskPayload {
    title: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    description: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    priority: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct InboxCaptureResult {
    pub id: String,
    pub workspace_id: String,
    pub identifier: Option<String>,
    pub title: String,
    pub priority: Option<String>,
    pub suggested_node_id: Option<String>,
    pub suggested_node_name: Option<String>,
    pub tags: Vec<String>,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
struct HealthApiBody {
    status: Option<String>,
    service: Option<String>,
    database: Option<String>,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
struct InboxTaskApiBody {
    id: String,
    workspace_id: String,
    identifier: Option<String>,
    title: String,
    priority: Option<String>,
}

#[derive(Debug, Clone, Deserialize)]
struct ApiErrorBody {
    message: Option<String>,
    code: Option<String>,
}

pub struct LearningOsClient {
    session: Mutex<Option<OriginSession>>,
}

impl LearningOsClient {
    fn build_http_client() -> Result<Client, String> {
        Client::builder()
            .cookie_store(true)
            .connect_timeout(Duration::from_secs(5))
            .timeout(Duration::from_secs(12))
            .user_agent(DESKTOP_USER_AGENT)
            .build()
            .map_err(|err| format!("Failed to initialize HTTP client: {}", err))
    }

    pub fn new() -> Result<Self, String> {
        // Validate that reqwest client construction works at startup.
        let _ = Self::build_http_client()?;
        Ok(Self {
            session: Mutex::new(None),
        })
    }

    /// Ensures the active session (both cookie jar and Bearer/Refresh tokens) belongs to `server_url`'s
    /// canonical origin. If the origin changed, all previous tokens and cookies are discarded immediately.
    fn ensure_origin_session(&self, server_url: &str) -> Result<(String, String, Client), String> {
        let base = normalize_server_url(server_url)?;
        let origin = canonical_origin(&base)?;
        let mut guard = self
            .session
            .lock()
            .map_err(|_| "HTTP session lock poisoned".to_string())?;

        let needs_reset = match guard.as_ref() {
            Some(existing) => existing.origin != origin,
            None => true,
        };
        if needs_reset {
            let http = Self::build_http_client()?;
            *guard = Some(OriginSession {
                origin: origin.clone(),
                http: http.clone(),
                tokens: None,
            });
            return Ok((base, origin, http));
        }

        let http = guard
            .as_ref()
            .expect("session was just checked to be Some")
            .http
            .clone();
        Ok((base, origin, http))
    }

    pub fn clear_if_origin_changed(&self, new_server_url: &str) {
        let next_origin = canonical_origin(new_server_url).ok();
        if let Ok(mut guard) = self.session.lock() {
            let should_clear = match (guard.as_ref(), next_origin.as_deref()) {
                (Some(existing), Some(target)) => existing.origin != target,
                (Some(_), None) => true,
                (None, _) => false,
            };
            if should_clear {
                *guard = None;
            }
        }
    }

    fn current_access_token_for(&self, expected_origin: &str) -> Option<String> {
        self.session.lock().ok().and_then(|g| {
            g.as_ref().and_then(|s| {
                if s.origin != expected_origin {
                    return None;
                }
                s.tokens.as_ref().and_then(|t| {
                    if t.origin == expected_origin {
                        Some(t.access_token.clone())
                    } else {
                        None
                    }
                })
            })
        })
    }

    fn current_refresh_token_for(&self, expected_origin: &str) -> Option<String> {
        self.session.lock().ok().and_then(|g| {
            g.as_ref().and_then(|s| {
                if s.origin != expected_origin {
                    return None;
                }
                s.tokens.as_ref().and_then(|t| {
                    if t.origin == expected_origin {
                        Some(t.refresh_token.clone())
                    } else {
                        None
                    }
                })
            })
        })
    }

    fn store_tokens_for(&self, origin: &str, access_token: String, refresh_token: String) {
        if let Ok(mut guard) = self.session.lock() {
            if let Some(session) = guard.as_mut() {
                if session.origin == origin {
                    session.tokens = Some(AuthTokens {
                        origin: origin.to_string(),
                        access_token,
                        refresh_token,
                    });
                }
            }
        }
    }

    fn clear_tokens_for(&self, origin: &str) {
        if let Ok(mut guard) = self.session.lock() {
            if let Some(session) = guard.as_mut() {
                if session.origin == origin {
                    session.tokens = None;
                }
            }
        }
    }

    fn clear_session(&self) {
        if let Ok(mut guard) = self.session.lock() {
            *guard = None;
        }
    }

    fn with_auth(&self, builder: RequestBuilder, origin: &str) -> RequestBuilder {
        let builder = builder.header("Origin", origin);
        if let Some(token) = self.current_access_token_for(origin) {
            builder.bearer_auth(token)
        } else {
            builder
        }
    }

    pub async fn try_refresh_tokens(&self, base: &str, origin: &str, http: &Client) -> bool {
        let refresh_token = self.current_refresh_token_for(origin);
        let endpoint = format!("{}/api/v1/auth/refresh", base);
        let mut req = http.post(&endpoint).header("Origin", origin);
        if let Some(rt) = refresh_token {
            req = req.json(&serde_json::json!({ "refreshToken": rt }));
        }
        let Ok(resp) = req.send().await else {
            return false;
        };
        if !resp.status().is_success() {
            self.clear_tokens_for(origin);
            return false;
        }
        if let Ok(body) = resp.json::<AuthTokenResponse>().await {
            self.store_tokens_for(origin, body.access_token, body.refresh_token);
            return true;
        }
        false
    }

    pub async fn probe_health(&self, server_url: &str) -> Result<HealthStatus, String> {
        let base = normalize_server_url(server_url)?;
        let endpoint = format!("{}/api/v1/health", base);
        // Health probe uses a fresh cookie-less request so probing another server never leaks or disturbs credentials.
        let probe_client = Client::builder()
            .connect_timeout(Duration::from_secs(5))
            .timeout(Duration::from_secs(12))
            .user_agent(DESKTOP_USER_AGENT)
            .build()
            .map_err(|err| format!("Failed to initialize HTTP client: {}", err))?;

        match probe_client.get(&endpoint).send().await {
            Ok(resp) => {
                let is_ok = resp.status().is_success();
                let status_code = resp.status().as_u16();
                let body = resp.json::<HealthApiBody>().await.ok();
                Ok(HealthStatus {
                    online: is_ok,
                    status: body
                        .as_ref()
                        .and_then(|b| b.status.clone())
                        .unwrap_or_else(|| {
                            if is_ok {
                                "UP".to_string()
                            } else {
                                format!("HTTP_{}", status_code)
                            }
                        }),
                    database: body.as_ref().and_then(|b| b.database.clone()),
                    service: body.as_ref().and_then(|b| b.service.clone()),
                    error: if is_ok {
                        None
                    } else {
                        Some(format!("Server responded with HTTP {}", status_code))
                    },
                })
            }
            Err(err) => Ok(HealthStatus {
                online: false,
                status: "OFFLINE".to_string(),
                database: None,
                service: None,
                error: Some(err.to_string()),
            }),
        }
    }

    pub async fn get_session(&self, server_url: &str) -> Result<SessionState, String> {
        let (base, origin, http) = self.ensure_origin_session(server_url)?;
        let endpoint = format!("{}/api/v1/auth/session", base);
        let resp = self
            .with_auth(http.get(&endpoint), &origin)
            .send()
            .await
            .map_err(|err| format!("Failed to reach session endpoint: {}", err))?;

        if !resp.status().is_success() {
            return Err(format!("Session check failed (HTTP {})", resp.status().as_u16()));
        }

        resp.json::<SessionState>()
            .await
            .map_err(|err| format!("Invalid session response: {}", err))
    }

    pub async fn login_account(
        &self,
        server_url: &str,
        email: &str,
        password: &str,
    ) -> Result<SessionState, String> {
        let (base, origin, http) = self.ensure_origin_session(server_url)?;
        let endpoint = format!("{}/api/v1/auth/login", base);
        let resp = http
            .post(&endpoint)
            .header("Origin", &origin)
            .json(&serde_json::json!({
                "email": email.trim(),
                "password": password,
                "deviceLabel": "Learning OS Desktop"
            }))
            .send()
            .await
            .map_err(|err| format!("Failed to contact login endpoint: {}", err))?;

        if !resp.status().is_success() {
            let status = resp.status().as_u16();
            let detail = resp
                .json::<ApiErrorBody>()
                .await
                .ok()
                .and_then(|e| e.message.or(e.code))
                .unwrap_or_else(|| format!("HTTP {}", status));
            return Err(format!("Login failed: {}", detail));
        }

        let body = resp
            .json::<AuthTokenResponse>()
            .await
            .map_err(|err| format!("Invalid login response: {}", err))?;
        self.store_tokens_for(&origin, body.access_token, body.refresh_token);
        Ok(body.session)
    }

    pub async fn logout_owner(&self, server_url: &str) -> Result<(), String> {
        let (base, origin, http) = self.ensure_origin_session(server_url)?;
        let endpoint = format!("{}/api/v1/auth/logout", base);
        let resp = self
            .with_auth(http.post(&endpoint), &origin)
            .send()
            .await
            .map_err(|err| format!("Failed to reach logout endpoint: {}", err))?;
        self.clear_session();

        if !resp.status().is_success() {
            return Err(format!("Logout failed (HTTP {})", resp.status().as_u16()));
        }
        Ok(())
    }

    pub async fn list_workspaces(&self, server_url: &str) -> Result<Vec<WorkspaceSummary>, String> {
        let (base, origin, http) = self.ensure_origin_session(server_url)?;
        let endpoint = format!("{}/api/v1/workspaces", base);
        let mut resp = self
            .with_auth(http.get(&endpoint), &origin)
            .send()
            .await
            .map_err(|err| format!("Failed to fetch workspaces: {}", err))?;

        if resp.status().as_u16() == 401 && self.try_refresh_tokens(&base, &origin, &http).await {
            resp = self
                .with_auth(http.get(&endpoint), &origin)
                .send()
                .await
                .map_err(|err| format!("Failed to fetch workspaces: {}", err))?;
        }

        if resp.status().as_u16() == 401 {
            return Err("UNAUTHORIZED".to_string());
        }
        if !resp.status().is_success() {
            return Err(format!(
                "Failed to fetch workspaces (HTTP {})",
                resp.status().as_u16()
            ));
        }

        resp.json::<Vec<WorkspaceSummary>>()
            .await
            .map_err(|err| format!("Invalid workspace list response: {}", err))
    }

    pub async fn list_knowledge_nodes(
        &self,
        server_url: &str,
        workspace_id: &str,
    ) -> Result<Vec<KnowledgeNodeSummary>, String> {
        let (base, origin, http) = self.ensure_origin_session(server_url)?;
        let endpoint = format!("{}/api/v1/workspaces/{}/tree", base, workspace_id);
        let mut resp = self
            .with_auth(http.get(&endpoint), &origin)
            .send()
            .await
            .map_err(|err| format!("Failed to fetch knowledge tree: {}", err))?;

        if resp.status().as_u16() == 401 && self.try_refresh_tokens(&base, &origin, &http).await {
            resp = self
                .with_auth(http.get(&endpoint), &origin)
                .send()
                .await
                .map_err(|err| format!("Failed to fetch knowledge tree: {}", err))?;
        }

        if resp.status().as_u16() == 401 {
            return Err("UNAUTHORIZED".to_string());
        }
        if !resp.status().is_success() {
            return Err(format!(
                "Failed to fetch knowledge tree (HTTP {})",
                resp.status().as_u16()
            ));
        }

        let tree = resp
            .json::<Vec<KnowledgeTreeNode>>()
            .await
            .map_err(|err| format!("Invalid knowledge tree response: {}", err))?;

        Ok(flatten_knowledge_tree(&tree))
    }

    pub async fn create_inbox_task(
        &self,
        server_url: &str,
        workspace_id: &str,
        title: String,
        description: Option<String>,
        priority: Option<String>,
        suggested_node: Option<&KnowledgeNodeSummary>,
        tags: Vec<String>,
    ) -> Result<InboxCaptureResult, String> {
        let (base, origin, http) = self.ensure_origin_session(server_url)?;
        let endpoint = format!("{}/api/v1/workspaces/{}/inbox", base, workspace_id);
        let payload = CreateInboxTaskPayload {
            title,
            description,
            priority,
        };

        let mut resp = self
            .with_auth(http.post(&endpoint), &origin)
            .json(&payload)
            .send()
            .await
            .map_err(|err| format!("Failed to capture task to Inbox: {}", err))?;

        if resp.status().as_u16() == 401 && self.try_refresh_tokens(&base, &origin, &http).await {
            resp = self
                .with_auth(http.post(&endpoint), &origin)
                .json(&payload)
                .send()
                .await
                .map_err(|err| format!("Failed to capture task to Inbox: {}", err))?;
        }

        if resp.status().as_u16() == 401 {
            return Err("UNAUTHORIZED".to_string());
        }
        if !resp.status().is_success() {
            let status = resp.status().as_u16();
            let detail = resp
                .json::<ApiErrorBody>()
                .await
                .ok()
                .and_then(|e| e.message.or(e.code))
                .unwrap_or_else(|| format!("HTTP {}", status));
            return Err(format!("Inbox capture failed: {}", detail));
        }

        let created = resp
            .json::<InboxTaskApiBody>()
            .await
            .map_err(|err| format!("Invalid Inbox task response: {}", err))?;

        Ok(InboxCaptureResult {
            id: created.id,
            workspace_id: created.workspace_id,
            identifier: created.identifier,
            title: created.title,
            priority: created.priority,
            suggested_node_id: suggested_node.map(|n| n.id.clone()),
            suggested_node_name: suggested_node.map(|n| n.name.clone()),
            tags,
        })
    }

    /// Searches workspace knowledge nodes, tasks, reviews, and resources via V3.6 graph search.
    /// Uses the origin-scoped authenticated client and safely encodes CJK / symbol queries.
    pub async fn search_knowledge(
        &self,
        server_url: &str,
        workspace_id: &str,
        query: &str,
        limit: Option<u8>,
    ) -> Result<Vec<KnowledgeSearchHit>, String> {
        let trimmed = query.trim();
        if trimmed.is_empty() {
            return Ok(Vec::new());
        }
        let clamped_limit = limit.unwrap_or(15).clamp(1, 50);
        let limit_str = clamped_limit.to_string();

        let (base, origin, http) = self.ensure_origin_session(server_url)?;
        let endpoint = format!("{}/api/v1/workspaces/{}/graph/search", base, workspace_id);
        let query_params = [("q", trimmed), ("limit", limit_str.as_str())];

        let mut resp = self
            .with_auth(http.get(&endpoint).query(&query_params), &origin)
            .send()
            .await
            .map_err(|err| format!("Failed to search workspace knowledge: {}", err))?;

        if resp.status().as_u16() == 401 && self.try_refresh_tokens(&base, &origin, &http).await {
            resp = self
                .with_auth(http.get(&endpoint).query(&query_params), &origin)
                .send()
                .await
                .map_err(|err| format!("Failed to search workspace knowledge: {}", err))?;
        }

        if resp.status().as_u16() == 401 {
            return Err("UNAUTHORIZED".to_string());
        }
        if !resp.status().is_success() {
            let status = resp.status().as_u16();
            let detail = resp
                .json::<ApiErrorBody>()
                .await
                .ok()
                .and_then(|e| e.message.or(e.code))
                .unwrap_or_else(|| format!("HTTP {}", status));
            return Err(format!("Knowledge search failed: {}", detail));
        }

        resp.json::<Vec<KnowledgeSearchHit>>()
            .await
            .map_err(|err| format!("Invalid knowledge search response: {}", err))
    }

    /// Non-intrusive check against GitHub Releases using a fresh cookie-less HTTP client (4s timeout).
    /// Silently returns `None` on network errors, rate limits, drafts, prereleases, or up-to-date versions.
    pub async fn check_latest_release(&self) -> Option<ReleaseUpdateInfo> {
        let current_version = env!("CARGO_PKG_VERSION").to_string();
        let probe_client = Client::builder()
            .connect_timeout(Duration::from_secs(4))
            .timeout(Duration::from_secs(4))
            .user_agent(DESKTOP_USER_AGENT)
            .build()
            .ok()?;

        let resp = probe_client
            .get(GITHUB_LATEST_RELEASE_URL)
            .header("Accept", "application/vnd.github+json")
            .send()
            .await
            .ok()?;

        if !resp.status().is_success() {
            return None;
        }

        let body = resp.json::<GithubLatestReleaseBody>().await.ok()?;
        if body.draft || body.prerelease {
            return None;
        }

        let tag = body.tag_name?;
        let parsed_latest = parse_semver_strict(&tag)?;
        if !is_newer_semver(&current_version, &tag) {
            return None;
        }

        let release_url = body
            .html_url
            .filter(|u| u.starts_with("https://github.com/Han-B1ng/learning-os/releases"))
            .unwrap_or_else(|| GITHUB_RELEASES_FALLBACK_URL.to_string());

        Some(ReleaseUpdateInfo {
            current_version,
            latest_version: format!(
                "{}.{}.{}",
                parsed_latest.0, parsed_latest.1, parsed_latest.2
            ),
            release_url,
        })
    }
}

/// Strictly parses a stable `MAJOR.MINOR.PATCH` version string (with optional leading `v`/`V`).
/// Rejects prerelease tags, build metadata, leading zeros, or malformed inputs.
pub fn parse_semver_strict(raw: &str) -> Option<(u64, u64, u64)> {
    let trimmed = raw.trim();
    let without_v = trimmed
        .strip_prefix('v')
        .or_else(|| trimmed.strip_prefix('V'))
        .unwrap_or(trimmed);
    let mut parts = without_v.split('.');
    let major_str = parts.next()?;
    let minor_str = parts.next()?;
    let patch_str = parts.next()?;
    if parts.next().is_some() {
        return None;
    }

    for segment in [major_str, minor_str, patch_str] {
        if segment.is_empty() || !segment.chars().all(|c| c.is_ascii_digit()) {
            return None;
        }
        if segment.len() > 1 && segment.starts_with('0') {
            return None;
        }
    }

    Some((
        major_str.parse::<u64>().ok()?,
        minor_str.parse::<u64>().ok()?,
        patch_str.parse::<u64>().ok()?,
    ))
}

pub fn is_newer_semver(current: &str, candidate: &str) -> bool {
    match (parse_semver_strict(current), parse_semver_strict(candidate)) {
        (Some(cur), Some(cand)) => cand > cur,
        _ => false,
    }
}

pub fn flatten_knowledge_tree(tree: &[KnowledgeTreeNode]) -> Vec<KnowledgeNodeSummary> {
    let mut out = Vec::new();
    fn visit(nodes: &[KnowledgeTreeNode], out: &mut Vec<KnowledgeNodeSummary>) {
        for node in nodes {
            out.push(KnowledgeNodeSummary {
                id: node.id.clone(),
                name: node.name.clone(),
                parent_id: node.parent_id.clone(),
            });
            visit(&node.children, out);
        }
    }
    visit(tree, &mut out);
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn flattens_nested_knowledge_tree_in_preorder() {
        let tree = vec![KnowledgeTreeNode {
            id: "root-1".to_string(),
            name: "分布式系统".to_string(),
            parent_id: None,
            children: vec![
                KnowledgeTreeNode {
                    id: "child-1".to_string(),
                    name: "Raft".to_string(),
                    parent_id: Some("root-1".to_string()),
                    children: vec![],
                },
                KnowledgeTreeNode {
                    id: "child-2".to_string(),
                    name: "Paxos".to_string(),
                    parent_id: Some("root-1".to_string()),
                    children: vec![],
                },
            ],
        }];

        let flat = flatten_knowledge_tree(&tree);
        assert_eq!(flat.len(), 3);
        assert_eq!(flat[0].name, "分布式系统");
        assert_eq!(flat[1].name, "Raft");
        assert_eq!(flat[1].parent_id.as_deref(), Some("root-1"));
        assert_eq!(flat[2].name, "Paxos");
    }

    #[test]
    fn isolates_tokens_strictly_by_canonical_origin_across_host_port_and_scheme() {
        let client = LearningOsClient::new().unwrap();
        let (_, origin_a, _) = client
            .ensure_origin_session("http://localhost:8089/subpath")
            .unwrap();
        assert_eq!(origin_a, "http://localhost:8089");

        client.store_tokens_for(
            &origin_a,
            "access-token-a".to_string(),
            "refresh-token-a".to_string(),
        );
        assert_eq!(
            client.current_access_token_for("http://localhost:8089").as_deref(),
            Some("access-token-a")
        );
        assert_eq!(
            client.current_refresh_token_for("http://localhost:8089").as_deref(),
            Some("refresh-token-a")
        );

        // Different port, scheme, or host must NEVER read origin A's credentials.
        assert_eq!(client.current_access_token_for("http://localhost:8080"), None);
        assert_eq!(client.current_access_token_for("https://localhost:8089"), None);
        assert_eq!(
            client.current_access_token_for("http://learning.example.com:8089"),
            None
        );

        // Switching serverUrl to another port immediately clears previous origin's session.
        let (_, origin_b, _) = client
            .ensure_origin_session("http://localhost:8080")
            .unwrap();
        assert_eq!(origin_b, "http://localhost:8080");
        assert_eq!(client.current_access_token_for("http://localhost:8080"), None);
        assert_eq!(client.current_access_token_for("http://localhost:8089"), None);
        assert_eq!(client.current_refresh_token_for("http://localhost:8089"), None);
    }

    #[test]
    fn clear_if_origin_changed_clears_on_port_or_scheme_change_only() {
        let client = LearningOsClient::new().unwrap();
        let (_, origin, _) = client
            .ensure_origin_session("https://learning.example.com:443/")
            .unwrap();
        client.store_tokens_for(&origin, "tok-1".to_string(), "rt-1".to_string());

        // Same canonical origin (default port 443 omitted) keeps tokens intact.
        client.clear_if_origin_changed("https://learning.example.com/workbench");
        assert_eq!(
            client
                .current_access_token_for("https://learning.example.com")
                .as_deref(),
            Some("tok-1")
        );

        // Different scheme clears tokens immediately.
        client.clear_if_origin_changed("http://learning.example.com");
        assert_eq!(
            client.current_access_token_for("https://learning.example.com"),
            None
        );
    }

    #[test]
    fn never_leaks_bearer_or_cookies_when_switching_servers_over_http() {
        use std::io::{Read, Write};
        use std::net::TcpListener;
        use std::sync::{Arc, Mutex as StdMutex};
        use std::thread;

        let listener_a = TcpListener::bind("127.0.0.1:0").unwrap();
        let port_a = listener_a.local_addr().unwrap().port();
        let server_a = thread::spawn(move || {
            let (mut stream, _) = listener_a.accept().unwrap();
            let mut buf = [0u8; 4096];
            let _ = stream.read(&mut buf);
            let body = r#"{"session":{"authenticated":true,"authRequired":true},"accessToken":"secret-a-jwt","refreshToken":"secret-a-rt"}"#;
            let resp = format!(
                "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nSet-Cookie: los_access_token=cookie-a; Path=/api; HttpOnly\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{}",
                body.len(),
                body
            );
            let _ = stream.write_all(resp.as_bytes());
        });

        let listener_b = TcpListener::bind("127.0.0.1:0").unwrap();
        let port_b = listener_b.local_addr().unwrap().port();
        let captured_b = Arc::new(StdMutex::new(String::new()));
        let captured_b_clone = Arc::clone(&captured_b);
        let server_b = thread::spawn(move || {
            let (mut stream, _) = listener_b.accept().unwrap();
            let mut buf = [0u8; 4096];
            let n = stream.read(&mut buf).unwrap_or(0);
            *captured_b_clone.lock().unwrap() = String::from_utf8_lossy(&buf[..n]).to_string();
            let body = r#"{"authenticated":false,"authRequired":true}"#;
            let resp = format!(
                "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{}",
                body.len(),
                body
            );
            let _ = stream.write_all(resp.as_bytes());
        });

        tauri::async_runtime::block_on(async {
            let client = LearningOsClient::new().unwrap();
            let url_a = format!("http://127.0.0.1:{}", port_a);
            let url_b = format!("http://127.0.0.1:{}", port_b);

            let session_a = client
                .login_account(&url_a, "user@example.com", "StrongPass123!")
                .await
                .unwrap();
            assert!(session_a.authenticated);

            // Switch to Server B on a different port of the same host (127.0.0.1)
            let session_b = client.get_session(&url_b).await.unwrap();
            assert!(!session_b.authenticated);
        });

        server_a.join().unwrap();
        server_b.join().unwrap();

        let req_to_b = captured_b.lock().unwrap().to_lowercase();
        assert!(
            !req_to_b.contains("authorization:"),
            "Server B must not receive Authorization header from Server A: {}",
            req_to_b
        );
        assert!(
            !req_to_b.contains("cookie:"),
            "Server B must not receive Cookie header from Server A: {}",
            req_to_b
        );
        assert!(
            !req_to_b.contains("secret-a-jwt") && !req_to_b.contains("cookie-a"),
            "Server B must not receive any credential material from Server A"
        );
    }

    #[test]
    fn compares_strict_semver_versions_accurately() {
        assert_eq!(parse_semver_strict("3.7.0"), Some((3, 7, 0)));
        assert_eq!(parse_semver_strict("v3.8.1"), Some((3, 8, 1)));
        assert_eq!(parse_semver_strict("v3.8.0-rc.1"), None);
        assert_eq!(parse_semver_strict("03.7.0"), None);
        assert_eq!(parse_semver_strict("3.7"), None);

        assert!(is_newer_semver("3.7.0", "v3.7.1"));
        assert!(is_newer_semver("3.7.0", "3.8.0"));
        assert!(is_newer_semver("3.7.0", "4.0.0"));
        assert!(!is_newer_semver("3.7.0", "3.7.0"));
        assert!(!is_newer_semver("3.7.0", "v3.6.9"));
        assert!(!is_newer_semver("3.7.0", "v3.8.0-beta.1"));
    }

    #[test]
    fn deserializes_workspace_team_metadata_and_search_hits() {
        let ws_json = r#"{
            "id": "ws-1",
            "name": "Systems Lab",
            "icon": "cpu",
            "issuePrefix": "SYS",
            "teamId": "team-9",
            "teamName": "Core Infra",
            "myRole": "admin"
        }"#;
        let ws: WorkspaceSummary = serde_json::from_str(ws_json).unwrap();
        assert_eq!(ws.team_id.as_deref(), Some("team-9"));
        assert_eq!(ws.team_name.as_deref(), Some("Core Infra"));
        assert_eq!(ws.my_role.as_deref(), Some("admin"));

        let hit_json = r#"{
            "type": "task",
            "id": "task-1",
            "nodeId": "node-2",
            "taskId": "task-1",
            "label": "Implement Raft Snapshot",
            "identifier": "SYS-42",
            "nodePath": "Distributed / Raft",
            "snippet": "...InstallSnapshot RPC..."
        }"#;
        let hit: KnowledgeSearchHit = serde_json::from_str(hit_json).unwrap();
        assert_eq!(hit.hit_type, "task");
        assert_eq!(hit.identifier.as_deref(), Some("SYS-42"));
        assert_eq!(hit.node_path, "Distributed / Raft");
    }
}
