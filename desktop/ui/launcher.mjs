import { normalizeServerUrl } from './shared/capture-parser.mjs';

const invoke = (cmd, args = {}) => {
  const fn = window.__TAURI__?.core?.invoke ?? window.__TAURI_INTERNALS__?.invoke;
  if (!fn) {
    return Promise.reject(new Error('Tauri runtime is not available'));
  }
  return fn(cmd, args);
};

const els = {
  serverUrl: document.getElementById('server-url'),
  probeBtn: document.getElementById('probe-btn'),
  healthPill: document.getElementById('health-pill'),
  healthLabel: document.getElementById('health-label'),
  authSection: document.getElementById('auth-section'),
  authTitle: document.getElementById('auth-title'),
  unlockRow: document.getElementById('unlock-row'),
  emailInput: document.getElementById('email-input'),
  passcodeInput: document.getElementById('passcode-input'),
  unlockBtn: document.getElementById('unlock-btn'),
  logoutBtn: document.getElementById('logout-btn'),
  workspaceSelect: document.getElementById('workspace-select'),
  shortcutInput: document.getElementById('shortcut-input'),
  autoOpenCheckbox: document.getElementById('auto-open-checkbox'),
  feedback: document.getElementById('feedback'),
  saveBtn: document.getElementById('save-btn'),
  quickCaptureBtn: document.getElementById('quick-capture-btn'),
  openWorkbenchBtn: document.getElementById('open-workbench-btn'),
};

let currentConfig = {
  serverUrl: 'http://localhost:8089',
  defaultWorkspaceId: null,
  quickCaptureShortcut: 'CommandOrControl+Shift+Space',
  autoOpenWorkbench: false,
  lastLoginEmail: null,
};

function setFeedback(message, tone = '') {
  els.feedback.textContent = message;
  els.feedback.className = `feedback-line ${tone}`.trim();
}

function setHealthBadge(state, label) {
  els.healthPill.className = `status-pill ${state}`.trim();
  els.healthLabel.textContent = label;
}

function populateWorkspaces(workspaces, selectedId) {
  els.workspaceSelect.innerHTML = '';
  const autoOpt = document.createElement('option');
  autoOpt.value = '';
  autoOpt.textContent = 'Auto-select first workspace';
  els.workspaceSelect.appendChild(autoOpt);

  for (const ws of workspaces) {
    const opt = document.createElement('option');
    opt.value = ws.id;
    opt.textContent = ws.issuePrefix ? `${ws.name} (${ws.issuePrefix})` : ws.name;
    els.workspaceSelect.appendChild(opt);
  }

  els.workspaceSelect.value = selectedId ?? '';
}

async function refreshServerState(serverUrl, { allowAutoOpen = false } = {}) {
  let normalized;
  try {
    normalized = normalizeServerUrl(serverUrl);
  } catch (err) {
    setHealthBadge('offline', 'Invalid URL');
    setFeedback(err.message, 'error');
    return false;
  }

  setHealthBadge('', 'Checking...');
  try {
    const health = await invoke('probe_server_health', { serverUrl: normalized });
    if (!health.online) {
      setHealthBadge('offline', `Offline (${health.status})`);
      els.authSection.classList.add('hidden');
      setFeedback(health.error ?? 'Could not reach server health endpoint.', 'error');
      return false;
    }

    const dbText = health.database ? ` · DB ${health.database}` : '';
    setHealthBadge('online', `Online${dbText}`);

    const session = await invoke('get_auth_session', { serverUrl: normalized });
    if (session.authRequired && !session.authenticated) {
      els.authSection.classList.remove('hidden', 'unlocked');
      els.authTitle.textContent = 'Account sign-in required for Quick Capture';
      els.unlockRow.classList.remove('hidden');
      els.logoutBtn?.classList.add('hidden');
      setFeedback('Server is online. Sign in with your account for Quick Capture or open Workbench directly.');
    } else {
      if (session.authenticated && session.user) {
        els.authSection.classList.remove('hidden');
        els.authSection.classList.add('unlocked');
        const label = session.user.displayName
          ? `${session.user.displayName} (${session.user.email ?? ''})`
          : session.user.email ?? 'Signed in';
        els.authTitle.textContent = `Signed in as ${label}`;
        els.unlockRow.classList.add('hidden');
        els.logoutBtn?.classList.remove('hidden');
      } else {
        els.authSection.classList.add('hidden');
      }

      const workspaces = await invoke('list_workspaces', { serverUrl: normalized });
      populateWorkspaces(workspaces, currentConfig.defaultWorkspaceId);
      setFeedback(`Connected to ${normalized} (${workspaces.length} workspace${workspaces.length === 1 ? '' : 's'}).`, 'success');
    }

    if (allowAutoOpen && currentConfig.autoOpenWorkbench) {
      await invoke('open_workbench', { serverUrl: normalized });
    }
    return true;
  } catch (err) {
    setHealthBadge('offline', 'Unavailable');
    setFeedback(String(err), 'error');
    return false;
  }
}

async function saveConfig() {
  const nextConfig = {
    serverUrl: normalizeServerUrl(els.serverUrl.value),
    defaultWorkspaceId: els.workspaceSelect.value || null,
    quickCaptureShortcut: els.shortcutInput.value.trim(),
    autoOpenWorkbench: els.autoOpenCheckbox.checked,
    lastLoginEmail: els.emailInput?.value.trim() || currentConfig.lastLoginEmail || null,
  };
  currentConfig = await invoke('save_desktop_config', { config: nextConfig });
  els.serverUrl.value = currentConfig.serverUrl;
  els.shortcutInput.value = currentConfig.quickCaptureShortcut;
  return currentConfig;
}

document.querySelectorAll('[data-preset]').forEach((btn) => {
  btn.addEventListener('click', () => {
    els.serverUrl.value = btn.dataset.preset;
    refreshServerState(els.serverUrl.value);
  });
});

els.probeBtn.addEventListener('click', () => {
  refreshServerState(els.serverUrl.value);
});

els.unlockBtn.addEventListener('click', async () => {
  const email = els.emailInput?.value.trim() ?? '';
  const passcode = els.passcodeInput.value;
  if (!passcode) {
    setFeedback('Please enter your password or legacy owner passcode.', 'error');
    return;
  }
  els.unlockBtn.disabled = true;
  try {
    const serverUrl = normalizeServerUrl(els.serverUrl.value);
    if (email) {
      await invoke('login_server', { email, password: passcode, serverUrl });
      currentConfig.lastLoginEmail = email;
      await saveConfig().catch(() => {});
    } else {
      await invoke('unlock_server', { passcode, serverUrl });
    }
    els.passcodeInput.value = '';
    setFeedback('Signed in for desktop Quick Capture.', 'success');
    await refreshServerState(els.serverUrl.value);
  } catch (err) {
    setFeedback(String(err), 'error');
  } finally {
    els.unlockBtn.disabled = false;
  }
});

els.logoutBtn?.addEventListener('click', async () => {
  try {
    await invoke('logout_server', { serverUrl: normalizeServerUrl(els.serverUrl.value) });
    setFeedback('Signed out from desktop Quick Capture.');
    await refreshServerState(els.serverUrl.value);
  } catch (err) {
    setFeedback(String(err), 'error');
  }
});

els.passcodeInput.addEventListener('keydown', (event) => {
  if (event.key === 'Enter') {
    event.preventDefault();
    els.unlockBtn.click();
  }
});

els.saveBtn.addEventListener('click', async () => {
  try {
    await saveConfig();
    setFeedback('Settings saved and global shortcut updated.', 'success');
  } catch (err) {
    setFeedback(String(err), 'error');
  }
});

els.quickCaptureBtn.addEventListener('click', async () => {
  try {
    await saveConfig();
    await invoke('show_quick_capture_window');
  } catch (err) {
    setFeedback(String(err), 'error');
  }
});

els.openWorkbenchBtn.addEventListener('click', async () => {
  try {
    const saved = await saveConfig();
    await invoke('open_workbench', { serverUrl: saved.serverUrl });
  } catch (err) {
    setFeedback(String(err), 'error');
  }
});

async function bootstrap() {
  try {
    currentConfig = await invoke('get_desktop_config');
    els.serverUrl.value = currentConfig.serverUrl;
    els.shortcutInput.value = currentConfig.quickCaptureShortcut;
    els.autoOpenCheckbox.checked = Boolean(currentConfig.autoOpenWorkbench);
    if (els.emailInput && currentConfig.lastLoginEmail) {
      els.emailInput.value = currentConfig.lastLoginEmail;
    }
    await refreshServerState(currentConfig.serverUrl, { allowAutoOpen: true });
  } catch (err) {
    setHealthBadge('offline', 'Init Error');
    setFeedback(String(err), 'error');
  }
}

bootstrap();
