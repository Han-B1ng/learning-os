use crate::windows::{
    open_settings_in_main_window, show_main_window, show_quick_capture,
};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Arc;
use tauri::{
    menu::{MenuBuilder, MenuItemBuilder},
    tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent},
    AppHandle,
};

pub const TRAY_MENU_QUICK_CAPTURE: &str = "tray_quick_capture";
pub const TRAY_MENU_OPEN_WORKBENCH: &str = "tray_open_workbench";
pub const TRAY_MENU_SETTINGS: &str = "tray_settings";
pub const TRAY_MENU_QUIT: &str = "tray_quit";

pub fn setup_tray(app: &AppHandle, is_quitting: Arc<AtomicBool>) -> Result<(), String> {
    let quick_capture_item = MenuItemBuilder::with_id(
        TRAY_MENU_QUICK_CAPTURE,
        "Quick Capture (Cmd/Ctrl+Shift+Space)",
    )
    .build(app)
    .map_err(|err| format!("Failed to create Quick Capture menu item: {}", err))?;

    let open_workbench_item = MenuItemBuilder::with_id(TRAY_MENU_OPEN_WORKBENCH, "Open Workbench")
        .build(app)
        .map_err(|err| format!("Failed to create Open Workbench menu item: {}", err))?;

    let settings_item =
        MenuItemBuilder::with_id(TRAY_MENU_SETTINGS, "Server & Shortcut Settings...")
            .build(app)
            .map_err(|err| format!("Failed to create Settings menu item: {}", err))?;

    let quit_item = MenuItemBuilder::with_id(TRAY_MENU_QUIT, "Quit Learning OS")
        .build(app)
        .map_err(|err| format!("Failed to create Quit menu item: {}", err))?;

    let menu = MenuBuilder::new(app)
        .item(&quick_capture_item)
        .separator()
        .item(&open_workbench_item)
        .item(&settings_item)
        .separator()
        .item(&quit_item)
        .build()
        .map_err(|err| format!("Failed to build tray menu: {}", err))?;

    let mut tray_builder = TrayIconBuilder::with_id("learning-os-tray")
        .tooltip("Learning OS Desktop")
        .menu(&menu)
        .show_menu_on_left_click(false)
        .on_menu_event(move |app_handle, event| match event.id().as_ref() {
            TRAY_MENU_QUICK_CAPTURE => {
                let _ = show_quick_capture(app_handle);
            }
            TRAY_MENU_OPEN_WORKBENCH => {
                let _ = show_main_window(app_handle);
            }
            TRAY_MENU_SETTINGS => {
                let _ = open_settings_in_main_window(app_handle);
            }
            TRAY_MENU_QUIT => {
                is_quitting.store(true, Ordering::SeqCst);
                app_handle.exit(0);
            }
            _ => {}
        })
        .on_tray_icon_event(|tray, event| {
            if let TrayIconEvent::Click {
                button: MouseButton::Left,
                button_state: MouseButtonState::Up,
                ..
            } = event
            {
                let _ = show_main_window(tray.app_handle());
            }
        });

    if let Some(icon) = app.default_window_icon().cloned() {
        tray_builder = tray_builder.icon(icon);
    }

    tray_builder
        .build(app)
        .map_err(|err| format!("Failed to initialize system tray: {}", err))?;

    Ok(())
}
