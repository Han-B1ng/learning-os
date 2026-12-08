use crate::config::normalize_server_url;
use crate::parser::KnowledgeNodeSummary;
use reqwest::Client;
use serde::{Deserialize, Serialize};
use std::time::Duration;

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
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SessionState {
    pub authenticated: bool,
    pub auth_required: bool,
    pub user: Option<SessionUser>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct WorkspaceSummary {
    pub id: String,
    pub name: String,
    pub icon: Option<String>,
    pub issue_prefix: Option<String>,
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
    http: Client,
}

impl LearningOsClient {
    pub fn new() -> Result<Self, String> {
        let http = Client::builder()
            .cookie_store(true)
            .connect_timeout(Duration::from_secs(5))
            .timeout(Duration::from_secs(12))
            .user_agent("LearningOS-Desktop/0.1.0")
            .build()
            .map_err(|err| format!("Failed to initialize HTTP client: {}", err))?;

        Ok(Self { http })
    }

    pub async fn probe_health(&self, server_url: &str) -> Result<HealthStatus, String> {
        let base = normalize_server_url(server_url)?;
        let endpoint = format!("{}/api/v1/health", base);

        match self.http.get(&endpoint).send().await {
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
        let base = normalize_server_url(server_url)?;
        let endpoint = format!("{}/api/v1/auth/session", base);
        let resp = self
            .http
            .get(&endpoint)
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

    pub async fn unlock_owner(
        &self,
        server_url: &str,
        passcode: &str,
    ) -> Result<SessionState, String> {
        let base = normalize_server_url(server_url)?;
        let endpoint = format!("{}/api/v1/auth/unlock", base);
        let resp = self
            .http
            .post(&endpoint)
            .json(&serde_json::json!({ "passcode": passcode }))
            .send()
            .await
            .map_err(|err| format!("Failed to contact unlock endpoint: {}", err))?;

        if !resp.status().is_success() {
            let status = resp.status().as_u16();
            let detail = resp
                .json::<ApiErrorBody>()
                .await
                .ok()
                .and_then(|e| e.message.or(e.code))
                .unwrap_or_else(|| format!("HTTP {}", status));
            return Err(format!("Unlock failed: {}", detail));
        }

        resp.json::<SessionState>()
            .await
            .map_err(|err| format!("Invalid unlock response: {}", err))
    }

    pub async fn logout_owner(&self, server_url: &str) -> Result<(), String> {
        let base = normalize_server_url(server_url)?;
        let endpoint = format!("{}/api/v1/auth/logout", base);
        let resp = self
            .http
            .post(&endpoint)
            .send()
            .await
            .map_err(|err| format!("Failed to reach logout endpoint: {}", err))?;

        if !resp.status().is_success() {
            return Err(format!("Logout failed (HTTP {})", resp.status().as_u16()));
        }
        Ok(())
    }

    pub async fn list_workspaces(&self, server_url: &str) -> Result<Vec<WorkspaceSummary>, String> {
        let base = normalize_server_url(server_url)?;
        let endpoint = format!("{}/api/v1/workspaces", base);
        let resp = self
            .http
            .get(&endpoint)
            .send()
            .await
            .map_err(|err| format!("Failed to fetch workspaces: {}", err))?;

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
        let base = normalize_server_url(server_url)?;
        let endpoint = format!("{}/api/v1/workspaces/{}/tree", base, workspace_id);
        let resp = self
            .http
            .get(&endpoint)
            .send()
            .await
            .map_err(|err| format!("Failed to fetch knowledge tree: {}", err))?;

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
        let base = normalize_server_url(server_url)?;
        let endpoint = format!("{}/api/v1/workspaces/{}/inbox", base, workspace_id);
        let payload = CreateInboxTaskPayload {
            title,
            description,
            priority,
        };

        let resp = self
            .http
            .post(&endpoint)
            .json(&payload)
            .send()
            .await
            .map_err(|err| format!("Failed to capture task to Inbox: {}", err))?;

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
}
