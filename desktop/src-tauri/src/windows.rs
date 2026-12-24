use crate::config::normalize_server_url;
use std::process::Command;
use tauri::{
    AppHandle, Emitter, LogicalSize, Manager, PhysicalPosition, WebviewUrl, WebviewWindow,
    WebviewWindowBuilder, WindowEvent,
};
use url::Url;

pub const MAIN_WINDOW_LABEL: &str = "main";
pub const QUICK_CAPTURE_WINDOW_LABEL: &str = "quick-capture";

#[cfg(target_os = "macos")]
const MACOS_TITLEBAR_BRIDGE_SCRIPT: &str = r#"
(() => {
  if (window.__learningOsDesktopInsetApplied) return;
  window.__learningOsDesktopInsetApplied = true;
  const applyInset = () => {
    if (document.documentElement.dataset.desktopNativeShell === 'true') return;
    if (document.getElementById('learning-os-macos-drag-bar')) return;
    const style = document.createElement('style');
    style.id = 'learning-os-macos-inset-style';
    style.textContent = `
      html { --desktop-titlebar-height: 28px; }
      body { padding-top: 28px !important; box-sizing: border-box; }
      #learning-os-macos-drag-bar {
        position: fixed;
        top: 0;
        left: 0;
        right: 0;
        height: 28px;
        z-index: 99999;
        background: transparent;
        -webkit-app-region: drag;
        pointer-events: auto;
      }
    `;
    document.head?.appendChild(style);
    const bar = document.createElement('div');
    bar.id = 'learning-os-macos-drag-bar';
    bar.setAttribute('data-tauri-drag-region', '');
    document.body?.prepend(bar);
  };
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', applyInset, { once: true });
  } else {
    applyInset();
  }
})();
"#;

pub fn launcher_url() -> Url {
    #[cfg(target_os = "windows")]
    let raw = "http://tauri.localhost/index.html";
    #[cfg(not(target_os = "windows"))]
    let raw = "tauri://localhost/index.html";

    Url::parse(raw).expect("built-in launcher URL must be valid")
}

pub fn create_main_window(app: &AppHandle) -> Result<WebviewWindow, String> {
    if let Some(existing) = app.get_webview_window(MAIN_WINDOW_LABEL) {
        return Ok(existing);
    }

    let builder = WebviewWindowBuilder::new(
        app,
        MAIN_WINDOW_LABEL,
        WebviewUrl::App("index.html".into()),
    )
    .title("Learning OS")
    .inner_size(1320.0, 860.0)
    .min_inner_size(960.0, 640.0)
    .center()
    .visible(true);

    #[cfg(target_os = "macos")]
    let builder = builder
        .title_bar_style(tauri::TitleBarStyle::Overlay)
        .hidden_title(true)
        .initialization_script(MACOS_TITLEBAR_BRIDGE_SCRIPT);

    builder
        .build()
        .map_err(|err| format!("Failed to create main window: {}", err))
}

pub fn create_quick_capture_window(app: &AppHandle) -> Result<WebviewWindow, String> {
    if let Some(existing) = app.get_webview_window(QUICK_CAPTURE_WINDOW_LABEL) {
        return Ok(existing);
    }

    let window = WebviewWindowBuilder::new(
        app,
        QUICK_CAPTURE_WINDOW_LABEL,
        WebviewUrl::App("quick-capture.html".into()),
    )
    .title("Learning OS Quick Capture")
    .inner_size(640.0, 260.0)
    .resizable(false)
    .decorations(false)
    .always_on_top(true)
    .skip_taskbar(true)
    .visible(false)
    .center()
    .build()
    .map_err(|err| format!("Failed to create quick-capture window: {}", err))?;

    let handle = window.clone();
    window.on_window_event(move |event| {
        if let WindowEvent::Focused(false) = event {
            let _ = handle.hide();
        }
    });

    Ok(window)
}

pub fn position_quick_capture_window(window: &WebviewWindow) {
    if let Ok(Some(monitor)) = window.current_monitor() {
        let monitor_size = monitor.size();
        let monitor_pos = monitor.position();
        if let Ok(window_size) = window.outer_size() {
            let x = monitor_pos.x + (monitor_size.width as i32 - window_size.width as i32) / 2;
            let y = monitor_pos.y + (monitor_size.height as i32) / 5;
            let _ = window.set_position(PhysicalPosition::new(x, y));
            return;
        }
    }
    let _ = window.center();
}

pub fn show_quick_capture(app: &AppHandle) -> Result<(), String> {
    let window = create_quick_capture_window(app)?;
    position_quick_capture_window(&window);
    window
        .show()
        .map_err(|err| format!("Failed to show quick-capture window: {}", err))?;
    window
        .set_focus()
        .map_err(|err| format!("Failed to focus quick-capture window: {}", err))?;
    let _ = window.emit("quick-capture:opened", ());
    Ok(())
}

pub fn toggle_quick_capture(app: &AppHandle) -> Result<(), String> {
    let window = create_quick_capture_window(app)?;
    if window.is_visible().unwrap_or(false) {
        window
            .hide()
            .map_err(|err| format!("Failed to hide quick-capture window: {}", err))?;
    } else {
        show_quick_capture(app)?;
    }
    Ok(())
}

pub fn hide_quick_capture(app: &AppHandle) -> Result<(), String> {
    if let Some(window) = app.get_webview_window(QUICK_CAPTURE_WINDOW_LABEL) {
        window
            .hide()
            .map_err(|err| format!("Failed to hide quick-capture window: {}", err))?;
    }
    Ok(())
}

pub fn resize_quick_capture(app: &AppHandle, height: f64) -> Result<(), String> {
    if let Some(window) = app.get_webview_window(QUICK_CAPTURE_WINDOW_LABEL) {
        let clamped = height.clamp(240.0, 560.0);
        window
            .set_size(LogicalSize::new(640.0, clamped))
            .map_err(|err| format!("Failed to resize quick-capture window: {}", err))?;
    }
    Ok(())
}

/// Opens a validated `http://` or `https://` URL in the user's default system browser.
pub fn open_external_url(raw_url: &str) -> Result<(), String> {
    let trimmed = raw_url.trim();
    if trimmed.is_empty() {
        return Err("URL must not be empty".to_string());
    }
    let parsed = Url::parse(trimmed).map_err(|err| format!("Invalid URL '{}': {}", trimmed, err))?;
    match parsed.scheme() {
        "http" | "https" => {}
        scheme => {
            return Err(format!(
                "Unsupported URL scheme '{}': only http:// and https:// are allowed",
                scheme
            ));
        }
    }

    #[cfg(target_os = "macos")]
    let status = Command::new("open").arg(parsed.as_str()).spawn();

    #[cfg(target_os = "windows")]
    let status = Command::new("cmd")
        .args(["/C", "start", "", parsed.as_str()])
        .spawn();

    #[cfg(all(unix, not(target_os = "macos")))]
    let status = Command::new("xdg-open").arg(parsed.as_str()).spawn();

    status
        .map(|_| ())
        .map_err(|err| format!("Failed to open browser URL: {}", err))
}

pub fn show_main_window(app: &AppHandle) -> Result<WebviewWindow, String> {
    let window = create_main_window(app)?;
    let _ = window.unminimize();
    window
        .show()
        .map_err(|err| format!("Failed to show main window: {}", err))?;
    window
        .set_focus()
        .map_err(|err| format!("Failed to focus main window: {}", err))?;
    Ok(window)
}

pub fn open_workbench_in_main_window(app: &AppHandle, server_url: &str) -> Result<(), String> {
    let normalized = normalize_server_url(server_url)?;
    let parsed = Url::parse(&normalized)
        .map_err(|err| format!("Invalid workbench URL '{}': {}", normalized, err))?;
    let window = show_main_window(app)?;
    window
        .navigate(parsed)
        .map_err(|err| format!("Failed to navigate main window: {}", err))
}

pub fn open_settings_in_main_window(app: &AppHandle) -> Result<(), String> {
    let window = show_main_window(app)?;
    window
        .navigate(launcher_url())
        .map_err(|err| format!("Failed to navigate to launcher settings: {}", err))
}
