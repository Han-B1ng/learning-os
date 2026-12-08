# Learning OS Desktop (Tauri v2)

Lightweight cross-platform desktop companion for Learning OS (macOS-first, Windows-compatible).

## Architecture

Learning OS Desktop uses a **Native Launcher + Rust HTTP Session Bridge + Same-Origin Workbench Webview** architecture:

- **Same-origin Workbench**: Navigates the main Tauri webview directly to your configured Learning OS server (`http://localhost:8089`, `http://127.0.0.1:8080`, or any self-hosted `https://example.com` instance), preserving native HttpOnly cookies, TanStack Query caching, and real-time `/events` SSE updates with zero CORS friction.
- **Spotlight-style Quick Capture (`CommandOrControl+Shift+Space`)**: Borderless, always-on-top capture window that submits directly to `POST /api/v1/workspaces/{workspaceId}/inbox` through a cookie-aware Rust `reqwest` client (supporting `/api/v1/auth/unlock` when Owner Auth is enabled).
  - Supports inline priority tokens: `!p0`/`!urgent` (`urgent`), `!p1`/`!high` (`high`), `!p2`/`!medium` (`medium`), `!p3`/`!low` (`low`).
  - Supports `#section` tags with fuzzy matching against workspace knowledge nodes (preserved as `Suggested section: [[NodeName]]` in the Inbox task description without violating the Inbox `nodeId = null` invariant).
- **Menu Bar / System Tray**: Closing the main window hides it to the system tray so the global shortcut stays active; quit explicitly via the tray menu or `Cmd+Q`.
- **macOS Native Titlebar**: Uses `TitleBarStyle::Overlay` with a lightweight top drag-bar inset script on macOS, and clean native window decorations on Windows.

## Local Development

### Prerequisites

- Rust stable toolchain (`rustup` / `cargo`)
- Node.js 22+
- macOS: Xcode Command Line Tools (`xcode-select --install`)
- Windows: WebView2 Runtime & MSVC Build Tools

### Commands

```bash
# Run JS unit tests (no Rust required)
npm --prefix desktop test

# Regenerate RGBA PNG & ICO icons (Python 3 stdlib only)
npm --prefix desktop run icons

# Run Rust unit tests & compilation check
cargo test --manifest-path desktop/src-tauri/Cargo.toml
cargo check --manifest-path desktop/src-tauri/Cargo.toml --all-targets

# Launch desktop app in dev mode (after `npm --prefix desktop install`)
npm --prefix desktop run dev

# Build release bundle
npm --prefix desktop run build
```

## Configuration

Desktop settings are stored locally in the OS application config directory (`desktop-config.json`):

- `serverUrl`: Defaults to `http://localhost:8089` (Local Docker). Also offers a preset for `http://127.0.0.1:8080` (Local Dev) or any custom `https://...` instance URL. Only `http://` and `https://` URLs without embedded credentials are accepted.
- `defaultWorkspaceId`: Optional default workspace for Quick Capture (falls back to the first workspace).
- `quickCaptureShortcut`: Global shortcut string (default `CommandOrControl+Shift+Space`).
- `autoOpenWorkbench`: Automatically open the Workbench webview on startup when the server health probe succeeds.
