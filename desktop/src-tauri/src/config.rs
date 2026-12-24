use serde::{Deserialize, Serialize};
use std::collections::BTreeMap;
use std::fs;
use std::path::Path;
use url::Url;

pub const DEFAULT_SERVER_URL: &str = "http://localhost:8089";
pub const DEFAULT_QUICK_CAPTURE_SHORTCUT: &str = "CommandOrControl+Shift+Space";

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct DesktopConfig {
    pub server_url: String,
    pub default_workspace_id: Option<String>,
    #[serde(default)]
    pub workspace_by_origin: BTreeMap<String, String>,
    pub quick_capture_shortcut: String,
    pub auto_open_workbench: bool,
    #[serde(default)]
    pub last_login_email: Option<String>,
}

impl Default for DesktopConfig {
    fn default() -> Self {
        Self {
            server_url: DEFAULT_SERVER_URL.to_string(),
            default_workspace_id: None,
            workspace_by_origin: BTreeMap::new(),
            quick_capture_shortcut: DEFAULT_QUICK_CAPTURE_SHORTCUT.to_string(),
            auto_open_workbench: false,
            last_login_email: None,
        }
    }
}

impl DesktopConfig {
    /// Returns the persisted workspace ID for `server_url`'s canonical origin.
    /// Falls back to `default_workspace_id` only when `server_url` matches the configured server's origin.
    pub fn workspace_id_for_origin(&self, server_url: &str) -> Option<String> {
        let origin = canonical_origin(server_url).ok()?;
        if let Some(ws_id) = self.workspace_by_origin.get(&origin) {
            return Some(ws_id.clone());
        }
        if canonical_origin(&self.server_url).ok().as_deref() == Some(origin.as_str()) {
            return self.default_workspace_id.clone();
        }
        None
    }

    /// Persists or clears the active workspace ID for `server_url`'s canonical origin.
    pub fn set_workspace_for_origin(
        &mut self,
        server_url: &str,
        workspace_id: Option<String>,
    ) -> Result<(), String> {
        let origin = canonical_origin(server_url)?;
        let cleaned = workspace_id
            .map(|v| v.trim().to_string())
            .filter(|v| !v.is_empty());

        match cleaned.as_ref() {
            Some(id) => {
                self.workspace_by_origin.insert(origin.clone(), id.clone());
            }
            None => {
                self.workspace_by_origin.remove(&origin);
            }
        }

        if canonical_origin(&self.server_url).ok().as_deref() == Some(origin.as_str()) {
            self.default_workspace_id = cleaned;
        }
        Ok(())
    }
}

/// Validates and normalizes a Learning OS server URL.
/// Only `http://` and `https://` schemes are permitted to prevent unsafe navigation.
pub fn normalize_server_url(raw: &str) -> Result<String, String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return Err("Server URL must not be empty".to_string());
    }

    let parsed = Url::parse(trimmed)
        .map_err(|err| format!("Invalid server URL '{}': {}", trimmed, err))?;

    match parsed.scheme() {
        "http" | "https" => {}
        scheme => {
            return Err(format!(
                "Unsupported URL scheme '{}': only http:// and https:// are allowed",
                scheme
            ));
        }
    }

    if parsed.host_str().is_none() {
        return Err("Server URL must include a valid host".to_string());
    }

    if !parsed.username().is_empty() || parsed.password().is_some() {
        return Err("Server URL must not embed credentials".to_string());
    }

    if parsed.query().is_some() || parsed.fragment().is_some() {
        return Err("Server URL must not contain query parameters or fragments".to_string());
    }

    let normalized = parsed.as_str().trim_end_matches('/').to_string();
    Ok(normalized)
}

/// Extracts the canonical RFC 6454 origin (`scheme://host[:port]`) for a validated server URL.
/// Used to strictly isolate in-memory JWTs, refresh tokens, and cookie stores per server origin.
pub fn canonical_origin(raw: &str) -> Result<String, String> {
    let normalized = normalize_server_url(raw)?;
    let parsed = Url::parse(&normalized)
        .map_err(|err| format!("Invalid server URL '{}': {}", normalized, err))?;
    let origin = parsed.origin().ascii_serialization();
    if origin == "null" || origin.is_empty() {
        return Err(format!("Could not determine origin for '{}'", normalized));
    }
    Ok(origin)
}

pub fn normalize_shortcut(raw: &str) -> Result<String, String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return Err("Shortcut must not be empty".to_string());
    }
    if trimmed.len() > 64 {
        return Err("Shortcut is too long".to_string());
    }
    if !trimmed
        .chars()
        .all(|c| c.is_ascii_alphanumeric() || matches!(c, '+' | '-' | '_'))
    {
        return Err("Shortcut contains unsupported characters".to_string());
    }
    Ok(trimmed.to_string())
}

pub fn sanitize_config(mut config: DesktopConfig) -> Result<DesktopConfig, String> {
    config.server_url = normalize_server_url(&config.server_url)?;
    config.quick_capture_shortcut = normalize_shortcut(&config.quick_capture_shortcut)?;
    config.default_workspace_id = config
        .default_workspace_id
        .map(|v| v.trim().to_string())
        .filter(|v| !v.is_empty());

    let mut clean_map = BTreeMap::new();
    for (raw_origin, raw_ws_id) in config.workspace_by_origin {
        let trimmed_ws = raw_ws_id.trim();
        if trimmed_ws.is_empty() {
            continue;
        }
        if let Ok(origin) = canonical_origin(&raw_origin) {
            clean_map.insert(origin, trimmed_ws.to_string());
        }
    }
    config.workspace_by_origin = clean_map;

    if let Ok(current_origin) = canonical_origin(&config.server_url) {
        if let Some(ref ws_id) = config.default_workspace_id {
            config
                .workspace_by_origin
                .insert(current_origin, ws_id.clone());
        }
    }

    config.last_login_email = config
        .last_login_email
        .map(|v| v.trim().to_string())
        .filter(|v| !v.is_empty());
    Ok(config)
}

pub fn load_config_from_path(path: &Path) -> DesktopConfig {
    let Ok(contents) = fs::read_to_string(path) else {
        return DesktopConfig::default();
    };
    let Ok(parsed) = serde_json::from_str::<DesktopConfig>(&contents) else {
        return DesktopConfig::default();
    };
    sanitize_config(parsed).unwrap_or_default()
}

pub fn save_config_to_path(path: &Path, config: &DesktopConfig) -> Result<(), String> {
    if let Some(parent) = path.parent() {
        fs::create_dir_all(parent)
            .map_err(|err| format!("Failed to create config directory: {}", err))?;
    }
    let payload = serde_json::to_string_pretty(config)
        .map_err(|err| format!("Failed to serialize desktop config: {}", err))?;
    fs::write(path, payload).map_err(|err| format!("Failed to write desktop config: {}", err))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn normalizes_valid_http_and_https_urls() {
        assert_eq!(
            normalize_server_url(" http://localhost:8089/ ").unwrap(),
            "http://localhost:8089"
        );
        assert_eq!(
            normalize_server_url("https://example.com///").unwrap(),
            "https://example.com"
        );
        assert_eq!(
            normalize_server_url("http://127.0.0.1:8080/subpath/").unwrap(),
            "http://127.0.0.1:8080/subpath"
        );
    }

    #[test]
    fn rejects_unsafe_or_malformed_urls() {
        assert!(normalize_server_url("").is_err());
        assert!(normalize_server_url("javascript:alert(1)").is_err());
        assert!(normalize_server_url("file:///etc/passwd").is_err());
        assert!(normalize_server_url("data:text/html,hi").is_err());
        assert!(normalize_server_url("https://user:pass@example.com").is_err());
        assert!(normalize_server_url("https://example.com?token=1").is_err());
        assert!(normalize_server_url("https://example.com#frag").is_err());
    }

    #[test]
    fn extracts_canonical_origin_with_scheme_host_and_non_default_port() {
        assert_eq!(
            canonical_origin("HTTP://LOCALHOST:8089/subpath/").unwrap(),
            "http://localhost:8089"
        );
        assert_eq!(
            canonical_origin("http://learning.example.com:80/api").unwrap(),
            "http://learning.example.com"
        );
        assert_eq!(
            canonical_origin("https://learning.example.com:443/").unwrap(),
            "https://learning.example.com"
        );
        assert_eq!(
            canonical_origin("https://learning.example.com:8443/").unwrap(),
            "https://learning.example.com:8443"
        );
        assert_ne!(
            canonical_origin("http://localhost:8089").unwrap(),
            canonical_origin("http://localhost:8080").unwrap()
        );
        assert_ne!(
            canonical_origin("http://learning.example.com").unwrap(),
            canonical_origin("https://learning.example.com").unwrap()
        );
    }

    #[test]
    fn round_trips_config_json() {
        let mut path = std::env::temp_dir();
        path.push(format!(
            "learning-os-desktop-config-test-{}.json",
            std::process::id()
        ));

        let config = sanitize_config(DesktopConfig {
            server_url: "http://127.0.0.1:8080/".to_string(),
            default_workspace_id: Some("  ws-123  ".to_string()),
            workspace_by_origin: BTreeMap::new(),
            quick_capture_shortcut: "CommandOrControl+Shift+Space".to_string(),
            auto_open_workbench: true,
            last_login_email: Some("  user@example.com ".to_string()),
        })
        .unwrap();

        save_config_to_path(&path, &config).unwrap();
        let loaded = load_config_from_path(&path);
        let _ = fs::remove_file(&path);

        assert_eq!(loaded, config);
        assert_eq!(loaded.default_workspace_id.as_deref(), Some("ws-123"));
        assert_eq!(
            loaded.workspace_id_for_origin("http://127.0.0.1:8080").as_deref(),
            Some("ws-123")
        );
    }

    #[test]
    fn persists_active_workspace_separately_per_server_origin() {
        let mut config = DesktopConfig::default();
        config
            .set_workspace_for_origin("http://localhost:8089/workbench", Some("ws-local".to_string()))
            .unwrap();
        config
            .set_workspace_for_origin("https://learning.example.com:443/", Some("ws-team".to_string()))
            .unwrap();

        assert_eq!(
            config.workspace_id_for_origin("http://localhost:8089").as_deref(),
            Some("ws-local")
        );
        assert_eq!(
            config
                .workspace_id_for_origin("https://learning.example.com")
                .as_deref(),
            Some("ws-team")
        );
        assert_eq!(config.workspace_id_for_origin("http://localhost:8080"), None);

        // Clearing one origin does not affect another origin.
        config
            .set_workspace_for_origin("http://localhost:8089", None)
            .unwrap();
        assert_eq!(config.workspace_id_for_origin("http://localhost:8089"), None);
        assert_eq!(
            config
                .workspace_id_for_origin("https://learning.example.com")
                .as_deref(),
            Some("ws-team")
        );
    }
}
