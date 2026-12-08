use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct KnowledgeNodeSummary {
    pub id: String,
    pub name: String,
    pub parent_id: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct ParsedCapture {
    pub title: String,
    pub priority: Option<String>,
    pub tags: Vec<String>,
}

/// Parses Spotlight-style quick capture input.
///
/// Supported inline tokens:
/// - Priority: `!p0` / `!urgent` -> `urgent`, `!p1` / `!high` -> `high`,
///   `!p2` / `!medium` -> `medium`, `!p3` / `!low` -> `low`
/// - Knowledge section tags: `#分布式系统`, `#raft-consensus`, etc.
pub fn parse_quick_capture(raw: &str) -> ParsedCapture {
    let mut title_parts: Vec<&str> = Vec::new();
    let mut priority: Option<String> = None;
    let mut tags: Vec<String> = Vec::new();

    for token in raw.split_whitespace() {
        if let Some(parsed_priority) = parse_priority_token(token) {
            priority = Some(parsed_priority.to_string());
            continue;
        }

        if let Some(tag) = parse_tag_token(token) {
            if !tags.iter().any(|existing| existing.eq_ignore_ascii_case(&tag)) {
                tags.push(tag);
            }
            continue;
        }

        title_parts.push(token);
    }

    ParsedCapture {
        title: title_parts.join(" "),
        priority,
        tags,
    }
}

fn parse_priority_token(token: &str) -> Option<&'static str> {
    let stripped = token.strip_prefix('!')?;
    match stripped.to_ascii_lowercase().as_str() {
        "p0" | "urgent" => Some("urgent"),
        "p1" | "high" => Some("high"),
        "p2" | "medium" => Some("medium"),
        "p3" | "low" => Some("low"),
        _ => None,
    }
}

fn parse_tag_token(token: &str) -> Option<String> {
    let stripped = token.strip_prefix('#')?;
    let cleaned = stripped.trim_matches(|c: char| matches!(c, ',' | '.' | ';' | ':' | '，' | '。'));
    if cleaned.is_empty() {
        return None;
    }
    Some(cleaned.to_string())
}

/// Fuzzy-matches a `#tag` keyword against available knowledge nodes in the workspace.
/// Prefers exact case-insensitive match, then prefix match, then substring match.
pub fn match_knowledge_node<'a>(
    tags: &[String],
    nodes: &'a [KnowledgeNodeSummary],
) -> Option<&'a KnowledgeNodeSummary> {
    for tag in tags {
        let needle = tag.to_lowercase();

        if let Some(exact) = nodes.iter().find(|n| n.name.to_lowercase() == needle) {
            return Some(exact);
        }
        if let Some(prefix) = nodes
            .iter()
            .find(|n| n.name.to_lowercase().starts_with(&needle))
        {
            return Some(prefix);
        }
        if let Some(contains) = nodes
            .iter()
            .find(|n| n.name.to_lowercase().contains(&needle))
        {
            return Some(contains);
        }
    }
    None
}

/// Composes the optional Markdown description sent to `POST /api/v1/workspaces/{id}/inbox`.
/// Keeps the task in Inbox (`nodeId = null`) while preserving `[[NodeName]]` and `#tag` context.
pub fn build_inbox_description(
    user_note: Option<&str>,
    tags: &[String],
    matched_node: Option<&KnowledgeNodeSummary>,
) -> Option<String> {
    let mut sections: Vec<String> = Vec::new();

    if let Some(note) = user_note.map(str::trim).filter(|s| !s.is_empty()) {
        sections.push(note.to_string());
    }

    if let Some(node) = matched_node {
        sections.push(format!("Suggested section: [[{}]]", node.name));
    }

    if !tags.is_empty() {
        let formatted_tags = tags
            .iter()
            .map(|t| format!("#{}", t))
            .collect::<Vec<_>>()
            .join(" ");
        sections.push(format!("Captured tags: {}", formatted_tags));
    }

    if sections.is_empty() {
        None
    } else {
        Some(sections.join("\n\n"))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_priority_and_cjk_tags() {
        let parsed = parse_quick_capture("推导 Raft 日志复制安全性证明 #分布式系统 !p1");
        assert_eq!(parsed.title, "推导 Raft 日志复制安全性证明");
        assert_eq!(parsed.priority.as_deref(), Some("high"));
        assert_eq!(parsed.tags, vec!["分布式系统"]);
    }

    #[test]
    fn supports_all_priority_aliases_and_keeps_last_priority() {
        assert_eq!(
            parse_quick_capture("补齐红黑树旋转边界单测 !urgent").priority.as_deref(),
            Some("urgent")
        );
        assert_eq!(
            parse_quick_capture("整理笔记 !p0").priority.as_deref(),
            Some("urgent")
        );
        assert_eq!(
            parse_quick_capture("复习内存模型 !p2").priority.as_deref(),
            Some("medium")
        );
        assert_eq!(
            parse_quick_capture("顺手看一眼 !low").priority.as_deref(),
            Some("low")
        );
        assert_eq!(
            parse_quick_capture("先低后高 !p3 !HIGH").priority.as_deref(),
            Some("high")
        );
    }

    #[test]
    fn preserves_unrecognized_bang_tokens_and_deduplicates_tags() {
        let parsed = parse_quick_capture("Hello! #rust #RUST !unknown #algorithms");
        assert_eq!(parsed.title, "Hello! !unknown");
        assert_eq!(parsed.priority, None);
        assert_eq!(parsed.tags, vec!["rust", "algorithms"]);
    }

    #[test]
    fn matches_knowledge_nodes_by_exact_prefix_then_substring() {
        let nodes = vec![
            KnowledgeNodeSummary {
                id: "1".to_string(),
                name: "分布式系统原理".to_string(),
                parent_id: None,
            },
            KnowledgeNodeSummary {
                id: "2".to_string(),
                name: "分布式系统".to_string(),
                parent_id: None,
            },
            KnowledgeNodeSummary {
                id: "3".to_string(),
                name: "Rust 异步运行时".to_string(),
                parent_id: None,
            },
        ];

        let exact = match_knowledge_node(&["分布式系统".to_string()], &nodes).unwrap();
        assert_eq!(exact.id, "2");

        let substring = match_knowledge_node(&["异步".to_string()], &nodes).unwrap();
        assert_eq!(substring.id, "3");

        assert!(match_knowledge_node(&["数据库".to_string()], &nodes).is_none());
    }

    #[test]
    fn builds_description_with_backlink_and_tags() {
        let node = KnowledgeNodeSummary {
            id: "2".to_string(),
            name: "分布式系统".to_string(),
            parent_id: None,
        };
        let desc = build_inbox_description(
            Some("重点关注 Leader Completeness"),
            &["分布式系统".to_string()],
            Some(&node),
        )
        .unwrap();

        assert!(desc.contains("重点关注 Leader Completeness"));
        assert!(desc.contains("[[分布式系统]]"));
        assert!(desc.contains("#分布式系统"));
    }
}
