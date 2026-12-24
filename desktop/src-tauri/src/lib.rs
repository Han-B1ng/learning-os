pub mod client;
pub mod config;
pub mod parser;
pub mod tray;
pub mod windows;

use client::{
    HealthStatus, InboxCaptureResult, KnowledgeSearchHit, LearningOsClient, ReleaseUpdateInfo,
    SessionState, WorkspaceSummary,
};
use config::{load_config_from_path, sanitize_config, save_config_to_path, DesktopConfig};
use parser::{
    build_inbox_description, match_knowledge_node, parse_quick_capture, KnowledgeNodeSummary,
    ParsedCapture,
};
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use tauri::{AppHandle, Manager, State, WindowEvent};
use tauri_plugin_global_shortcut::{GlobalShortcutExt, ShortcutState};

pub struct AppState {
    pub config: Mutex<DesktopConfig>,
    pub config_path: PathBuf,
    pub client: LearningOsClient,
    pub is_quitting: Arc<AtomicBool>,
}

fn current_config(state: &AppState) -> Result<DesktopConfig, String> {
    state
        .config
        .lock()
        .map(|guard| guard.clone())
        .map_err(|_| "Desktop configuration lock poisoned".to_string())
}

fn register_quick_capture_shortcut(app: &AppHandle, shortcut: &str) -> Result<(), String> {
    let manager = app.global_shortcut();
    let _ = manager.unregister_all();
    manager
        .register(shortcut)
        .map_err(|err| format!("Failed to register global shortcut '{}': {}", shortcut, err))
}

#[tauri::command]
fn get_desktop_config(state: State<'_, AppState>) -> Result<DesktopConfig, String> {
    current_config(&state)
}

#[tauri::command]
fn save_desktop_config(
    app: AppHandle,
    state: State<'_, AppState>,
    config: DesktopConfig,
) -> Result<DesktopConfig, String> {
    let sanitized = sanitize_config(config)?;
    register_quick_capture_shortcut(&app, &sanitized.quick_capture_shortcut)?;
    save_config_to_path(&state.config_path, &sanitized)?;

    let mut guard = state
        .config
        .lock()
        .map_err(|_| "Desktop configuration lock poisoned".to_string())?;
    let previous_server_url = guard.server_url.clone();
    *guard = sanitized.clone();
    drop(guard);

    if previous_server_url != sanitized.server_url {
        state.client.clear_if_origin_changed(&sanitized.server_url);
    }
    Ok(sanitized)
}

#[tauri::command]
async fn probe_server_health(
    state: State<'_, AppState>,
    server_url: Option<String>,
) -> Result<HealthStatus, String> {
    let target = match server_url {
        Some(url) if !url.trim().is_empty() => url,
        _ => current_config(&state)?.server_url,
    };
    state.client.probe_health(&target).await
}

#[tauri::command]
async fn get_auth_session(
    state: State<'_, AppState>,
    server_url: Option<String>,
) -> Result<SessionState, String> {
    let target = match server_url {
        Some(url) if !url.trim().is_empty() => url,
        _ => current_config(&state)?.server_url,
    };
    state.client.get_session(&target).await
}

#[tauri::command]
async fn login_server(
    state: State<'_, AppState>,
    email: String,
    password: String,
    server_url: Option<String>,
) -> Result<SessionState, String> {
    let target = match server_url {
        Some(url) if !url.trim().is_empty() => url,
        _ => current_config(&state)?.server_url,
    };
    state.client.login_account(&target, &email, &password).await
}

#[tauri::command]
async fn logout_server(
    state: State<'_, AppState>,
    server_url: Option<String>,
) -> Result<(), String> {
    let target = match server_url {
        Some(url) if !url.trim().is_empty() => url,
        _ => current_config(&state)?.server_url,
    };
    state.client.logout_owner(&target).await
}

#[tauri::command]
async fn list_workspaces(
    state: State<'_, AppState>,
    server_url: Option<String>,
) -> Result<Vec<WorkspaceSummary>, String> {
    let target = match server_url {
        Some(url) if !url.trim().is_empty() => url,
        _ => current_config(&state)?.server_url,
    };
    state.client.list_workspaces(&target).await
}

#[tauri::command]
async fn list_knowledge_nodes(
    state: State<'_, AppState>,
    workspace_id: String,
    server_url: Option<String>,
) -> Result<Vec<KnowledgeNodeSummary>, String> {
    let target = match server_url {
        Some(url) if !url.trim().is_empty() => url,
        _ => current_config(&state)?.server_url,
    };
    state
        .client
        .list_knowledge_nodes(&target, &workspace_id)
        .await
}

#[tauri::command]
fn set_active_workspace(
    state: State<'_, AppState>,
    workspace_id: Option<String>,
    server_url: Option<String>,
) -> Result<DesktopConfig, String> {
    let mut guard = state
        .config
        .lock()
        .map_err(|_| "Desktop configuration lock poisoned".to_string())?;
    let target = match server_url {
        Some(url) if !url.trim().is_empty() => url,
        _ => guard.server_url.clone(),
    };
    guard.set_workspace_for_origin(&target, workspace_id)?;
    let updated = guard.clone();
    drop(guard);

    save_config_to_path(&state.config_path, &updated)?;
    Ok(updated)
}

#[tauri::command]
async fn search_knowledge(
    state: State<'_, AppState>,
    workspace_id: String,
    query: String,
    limit: Option<u8>,
    server_url: Option<String>,
) -> Result<Vec<KnowledgeSearchHit>, String> {
    let target = match server_url {
        Some(url) if !url.trim().is_empty() => url,
        _ => current_config(&state)?.server_url,
    };
    state
        .client
        .search_knowledge(&target, &workspace_id, &query, limit)
        .await
}

#[tauri::command]
async fn check_latest_release(state: State<'_, AppState>) -> Result<Option<ReleaseUpdateInfo>, String> {
    Ok(state.client.check_latest_release().await)
}

#[tauri::command]
fn open_external_url(url: String) -> Result<(), String> {
    windows::open_external_url(&url)
}

#[tauri::command]
fn resize_quick_capture_window(app: AppHandle, height: f64) -> Result<(), String> {
    windows::resize_quick_capture(&app, height)
}

#[tauri::command]
fn preview_quick_capture(input: String) -> ParsedCapture {
    parse_quick_capture(&input)
}

#[tauri::command]
async fn quick_capture_to_inbox(
    state: State<'_, AppState>,
    raw_input: String,
    workspace_id: Option<String>,
    note: Option<String>,
) -> Result<InboxCaptureResult, String> {
    let cfg = current_config(&state)?;
    let parsed = parse_quick_capture(&raw_input);
    if parsed.title.trim().is_empty() {
        return Err("Task title must not be empty".to_string());
    }

    let resolved_workspace_id = match workspace_id
        .map(|v| v.trim().to_string())
        .filter(|v| !v.is_empty())
        .or_else(|| cfg.workspace_id_for_origin(&cfg.server_url))
    {
        Some(id) => id,
        None => {
            let workspaces = state.client.list_workspaces(&cfg.server_url).await?;
            workspaces
                .into_iter()
                .next()
                .map(|ws| ws.id)
                .ok_or_else(|| "No workspace available on the configured server".to_string())?
        }
    };

    let matched_node = if !parsed.tags.is_empty() {
        state
            .client
            .list_knowledge_nodes(&cfg.server_url, &resolved_workspace_id)
            .await
            .ok()
            .and_then(|nodes| match_knowledge_node(&parsed.tags, &nodes).cloned())
    } else {
        None
    };

    let description = build_inbox_description(note.as_deref(), &parsed.tags, matched_node.as_ref());

    state
        .client
        .create_inbox_task(
            &cfg.server_url,
            &resolved_workspace_id,
            parsed.title,
            description,
            parsed.priority,
            matched_node.as_ref(),
            parsed.tags,
        )
        .await
}

#[tauri::command]
fn open_workbench(
    app: AppHandle,
    state: State<'_, AppState>,
    server_url: Option<String>,
) -> Result<(), String> {
    let target = match server_url {
        Some(url) if !url.trim().is_empty() => url,
        _ => current_config(&state)?.server_url,
    };
    windows::open_workbench_in_main_window(&app, &target)
}

#[tauri::command]
fn open_launcher_settings(app: AppHandle) -> Result<(), String> {
    windows::open_settings_in_main_window(&app)
}

#[tauri::command]
fn show_quick_capture_window(app: AppHandle) -> Result<(), String> {
    windows::show_quick_capture(&app)
}

#[tauri::command]
fn hide_quick_capture_window(app: AppHandle) -> Result<(), String> {
    windows::hide_quick_capture(&app)
}

pub fn run() {
    let is_quitting = Arc::new(AtomicBool::new(false));
    let quitting_for_tray = Arc::clone(&is_quitting);
    let quitting_for_window = Arc::clone(&is_quitting);

    tauri::Builder::default()
        .plugin(
            tauri_plugin_global_shortcut::Builder::new()
                .with_handler(|app, _shortcut, event| {
                    if event.state() == ShortcutState::Pressed {
                        let _ = windows::toggle_quick_capture(app);
                    }
                })
                .build(),
        )
        .setup(move |app| {
            let config_dir = app
                .path()
                .app_config_dir()
                .unwrap_or_else(|_| std::env::temp_dir().join("learning-os-desktop"));
            let config_path = config_dir.join("desktop-config.json");
            let loaded_config = load_config_from_path(&config_path);
            let shortcut = loaded_config.quick_capture_shortcut.clone();

            let client = LearningOsClient::new()
                .map_err(|err| Box::new(std::io::Error::other(err)) as Box<dyn std::error::Error>)?;

            app.manage(AppState {
                config: Mutex::new(loaded_config),
                config_path,
                client,
                is_quitting: Arc::clone(&is_quitting),
            });

            windows::create_main_window(app.handle())
                .map_err(|err| Box::new(std::io::Error::other(err)) as Box<dyn std::error::Error>)?;
            windows::create_quick_capture_window(app.handle())
                .map_err(|err| Box::new(std::io::Error::other(err)) as Box<dyn std::error::Error>)?;

            tray::setup_tray(app.handle(), quitting_for_tray)
                .map_err(|err| Box::new(std::io::Error::other(err)) as Box<dyn std::error::Error>)?;

            // Global shortcut registration may fail if another app owns the hotkey;
            // keep the app running so the user can change it in Settings.
            let _ = register_quick_capture_shortcut(app.handle(), &shortcut);

            Ok(())
        })
        .on_window_event(move |window, event| {
            if window.label() == windows::MAIN_WINDOW_LABEL {
                if let WindowEvent::CloseRequested { api, .. } = event {
                    if !quitting_for_window.load(Ordering::SeqCst) {
                        api.prevent_close();
                        let _ = window.hide();
                    }
                }
            }
        })
        .invoke_handler(tauri::generate_handler![
            get_desktop_config,
            save_desktop_config,
            set_active_workspace,
            probe_server_health,
            get_auth_session,
            login_server,
            logout_server,
            list_workspaces,
            list_knowledge_nodes,
            search_knowledge,
            check_latest_release,
            preview_quick_capture,
            quick_capture_to_inbox,
            open_workbench,
            open_launcher_settings,
            open_external_url,
            show_quick_capture_window,
            hide_quick_capture_window,
            resize_quick_capture_window
        ])
        .run(tauri::generate_context!())
        .expect("error while running Learning OS desktop application");
}
