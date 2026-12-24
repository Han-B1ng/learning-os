import { normalizeServerUrl } from './shared/capture-parser.mjs';
import {
  DESKTOP_APP_VERSION,
  buildSearchHitUrl,
  canonicalOrigin,
  formatUpdateBadgeText,
  formatWorkspaceOptionLabel,
  getPersistedWorkspaceId,
  getSearchHitTypeMeta,
  getWorkspaceScopeBadge,
  isNewerRelease,
  isValidSearchQuery,
  resolveActiveWorkspace,
} from './shared/desktop-helpers.mjs';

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
  updateBadge: document.getElementById('update-badge'),
  tabSettings: document.getElementById('tab-settings'),
  tabSearch: document.getElementById('tab-search'),
  settingsPanel: document.getElementById('settings-panel'),
  searchPanel: document.getElementById('search-panel'),
  workspaceScopeBadge: document.getElementById('workspace-scope-badge'),
  authSection: document.getElementById('auth-section'),
  authTitle: document.getElementById('auth-title'),
  unlockRow: document.getElementById('unlock-row'),
  emailInput: document.getElementById('email-input'),
  passcodeInput: document.getElementById('passcode-input'),
  unlockBtn: document.getElementById('unlock-btn'),
  logoutBtn: document.getElementById('logout-btn'),
  workspaceSelect: document.getElementById('workspace-select'),
  searchWorkspaceSelect: document.getElementById('search-workspace-select'),
  shortcutInput: document.getElementById('shortcut-input'),
  autoOpenCheckbox: document.getElementById('auto-open-checkbox'),
  feedback: document.getElementById('feedback'),
  saveBtn: document.getElementById('save-btn'),
  quickCaptureBtn: document.getElementById('quick-capture-btn'),
  openWorkbenchBtn: document.getElementById('open-workbench-btn'),
  searchInput: document.getElementById('launcher-search-input'),
  searchStatus: document.getElementById('launcher-search-status'),
  searchResults: document.getElementById('launcher-search-results'),
};

let currentConfig = {
  serverUrl: 'http://localhost:8089',
  defaultWorkspaceId: null,
  workspaceByOrigin: {},
  quickCaptureShortcut: 'CommandOrControl+Shift+Space',
  autoOpenWorkbench: false,
  lastLoginEmail: null,
};

let workspaces = [];
let activeMode = 'settings';
let searchHits = [];
let selectedHitIndex = -1;
let searchTimer = null;
let searchSeq = 0;

function setFeedback(message, tone = '') {
  els.feedback.textContent = message;
  els.feedback.className = `feedback-line ${tone}`.trim();
}

function setHealthBadge(state, label) {
  els.healthPill.className = `status-pill ${state}`.trim();
  els.healthLabel.textContent = label;
}

function updateScopeBadge(workspaceId) {
  const ws = workspaces.find((item) => item.id === workspaceId) ?? workspaces[0] ?? null;
  if (!ws) {
    els.workspaceScopeBadge.classList.add('hidden');
    return;
  }
  const badge = getWorkspaceScopeBadge(ws);
  els.workspaceScopeBadge.textContent = badge.label;
  els.workspaceScopeBadge.className = `scope-badge ${badge.kind}`;
}

function populateWorkspaces(list, selectedId) {
  workspaces = Array.isArray(list) ? list : [];

  els.workspaceSelect.innerHTML = '';
  const autoOpt = document.createElement('option');
  autoOpt.value = '';
  autoOpt.textContent = 'Auto-select first workspace';
  els.workspaceSelect.appendChild(autoOpt);

  els.searchWorkspaceSelect.innerHTML = '';
  if (workspaces.length === 0) {
    const emptyOpt = document.createElement('option');
    emptyOpt.value = '';
    emptyOpt.textContent = 'No workspace';
    els.searchWorkspaceSelect.appendChild(emptyOpt);
  }

  for (const ws of workspaces) {
    const label = formatWorkspaceOptionLabel(ws);

    const opt = document.createElement('option');
    opt.value = ws.id;
    opt.textContent = label;
    els.workspaceSelect.appendChild(opt);

    const searchOpt = document.createElement('option');
    searchOpt.value = ws.id;
    searchOpt.textContent = label;
    els.searchWorkspaceSelect.appendChild(searchOpt);
  }

  const effective = workspaces.some((w) => w.id === selectedId) ? selectedId : '';
  els.workspaceSelect.value = effective;
  const activeForSearch = effective || workspaces[0]?.id || '';
  els.searchWorkspaceSelect.value = activeForSearch;
  updateScopeBadge(activeForSearch);
}

function setMode(mode) {
  activeMode = mode === 'search' ? 'search' : 'settings';
  const isSearch = activeMode === 'search';
  els.tabSettings.classList.toggle('active', !isSearch);
  els.tabSearch.classList.toggle('active', isSearch);
  els.settingsPanel.classList.toggle('hidden', isSearch);
  els.searchPanel.classList.toggle('hidden', !isSearch);

  if (isSearch) {
    els.searchInput.focus();
    els.searchInput.select();
  }
}

function getEffectiveWorkspaceId() {
  const chosen = els.searchWorkspaceSelect.value || els.workspaceSelect.value;
  if (chosen) return chosen;
  return workspaces[0]?.id ?? null;
}

async function persistWorkspaceSelection(workspaceId) {
  const serverUrl = normalizeServerUrl(els.serverUrl.value);
  currentConfig = await invoke('set_active_workspace', {
    workspaceId: workspaceId || null,
    serverUrl,
  });
  els.workspaceSelect.value = workspaceId || '';
  if (workspaceId) {
    els.searchWorkspaceSelect.value = workspaceId;
  } else if (workspaces[0]) {
    els.searchWorkspaceSelect.value = workspaces[0].id;
  }
  updateScopeBadge(getEffectiveWorkspaceId());
}

function renderSearchResults() {
  els.searchResults.innerHTML = '';
  if (!isValidSearchQuery(els.searchInput.value)) {
    const empty = document.createElement('div');
    empty.className = 'search-empty';
    empty.textContent = 'Enter a keyword to search across nodes, tasks, reviews, and resources.';
    els.searchResults.appendChild(empty);
    return;
  }

  if (searchHits.length === 0) {
    const empty = document.createElement('div');
    empty.className = 'search-empty';
    empty.textContent = 'No matching knowledge items found.';
    els.searchResults.appendChild(empty);
    return;
  }

  searchHits.forEach((hit, index) => {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = `search-hit${index === selectedHitIndex ? ' selected' : ''}`;

    const top = document.createElement('div');
    top.className = 'search-hit-top';

    const meta = getSearchHitTypeMeta(hit.type);
    const badge = document.createElement('span');
    badge.className = `hit-type-badge ${meta.className}`;
    badge.textContent = meta.label;
    top.appendChild(badge);

    if (hit.identifier) {
      const idSpan = document.createElement('span');
      idSpan.className = 'search-hit-id';
      idSpan.textContent = hit.identifier;
      top.appendChild(idSpan);
    }

    const labelSpan = document.createElement('span');
    labelSpan.className = 'search-hit-label';
    labelSpan.textContent = hit.label || hit.id;
    top.appendChild(labelSpan);
    btn.appendChild(top);

    if (hit.nodePath) {
      const pathEl = document.createElement('div');
      pathEl.className = 'search-hit-path';
      pathEl.textContent = hit.nodePath;
      btn.appendChild(pathEl);
    }

    if (hit.snippet) {
      const snippetEl = document.createElement('div');
      snippetEl.className = 'search-hit-snippet';
      snippetEl.textContent = hit.snippet;
      btn.appendChild(snippetEl);
    }

    btn.addEventListener('click', () => openSearchHit(hit));
    els.searchResults.appendChild(btn);
  });
}

async function openSearchHit(hit) {
  try {
    const serverUrl = normalizeServerUrl(els.serverUrl.value || currentConfig.serverUrl);
    const url = buildSearchHitUrl(serverUrl, hit);
    await invoke('open_external_url', { url });
    els.searchStatus.textContent = `Opened ${hit.label || hit.id} in browser.`;
    els.searchStatus.className = 'feedback-line success';
  } catch (err) {
    els.searchStatus.textContent = String(err);
    els.searchStatus.className = 'feedback-line error';
  }
}

async function runSearchNow() {
  const query = els.searchInput.value;
  if (!isValidSearchQuery(query)) {
    searchHits = [];
    selectedHitIndex = -1;
    els.searchStatus.textContent = 'Type 1+ characters to search the active workspace.';
    els.searchStatus.className = 'feedback-line';
    renderSearchResults();
    return;
  }

  const workspaceId = getEffectiveWorkspaceId();
  if (!workspaceId) {
    els.searchStatus.textContent = 'Connect to a server and sign in to search.';
    els.searchStatus.className = 'feedback-line error';
    return;
  }

  const seq = ++searchSeq;
  els.searchStatus.textContent = 'Searching...';
  els.searchStatus.className = 'feedback-line';

  try {
    const serverUrl = normalizeServerUrl(els.serverUrl.value || currentConfig.serverUrl);
    const hits = await invoke('search_knowledge', {
      workspaceId,
      query: query.trim(),
      limit: 15,
      serverUrl,
    });
    if (seq !== searchSeq) return;
    searchHits = Array.isArray(hits) ? hits : [];
    selectedHitIndex = searchHits.length > 0 ? 0 : -1;
    els.searchStatus.textContent = `${searchHits.length} result${searchHits.length === 1 ? '' : 's'} found.`;
    els.searchStatus.className = 'feedback-line';
    renderSearchResults();
  } catch (err) {
    if (seq !== searchSeq) return;
    searchHits = [];
    selectedHitIndex = -1;
    els.searchStatus.textContent = String(err);
    els.searchStatus.className = 'feedback-line error';
    renderSearchResults();
  }
}

function scheduleSearch() {
  if (searchTimer) clearTimeout(searchTimer);
  searchTimer = setTimeout(() => {
    runSearchNow();
  }, 180);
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
      populateWorkspaces([], null);
      setFeedback(health.error ?? 'Could not reach server health endpoint.', 'error');
      return false;
    }

    const dbText = health.database ? ` · DB ${health.database}` : '';
    setHealthBadge('online', `Online${dbText}`);

    const session = await invoke('get_auth_session', { serverUrl: normalized });
    if (session.authRequired && !session.authenticated) {
      els.authSection.classList.remove('hidden', 'unlocked');
      els.authTitle.textContent = 'Account sign-in required for Quick Capture & Search';
      els.unlockRow.classList.remove('hidden');
      els.logoutBtn?.classList.add('hidden');
      populateWorkspaces([], null);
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

      const list = await invoke('list_workspaces', { serverUrl: normalized });
      const savedId = getPersistedWorkspaceId(currentConfig, normalized);
      const resolved = resolveActiveWorkspace(list, currentConfig, normalized);
      populateWorkspaces(list, savedId ?? resolved?.id ?? '');
      setFeedback(`Connected to ${normalized} (${list.length} workspace${list.length === 1 ? '' : 's'}).`, 'success');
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
  const normalizedUrl = normalizeServerUrl(els.serverUrl.value);
  const origin = canonicalOrigin(normalizedUrl);
  const nextWorkspaceByOrigin = { ...(currentConfig.workspaceByOrigin ?? {}) };
  const selectedWs = els.workspaceSelect.value || null;
  if (selectedWs) {
    nextWorkspaceByOrigin[origin] = selectedWs;
  } else {
    delete nextWorkspaceByOrigin[origin];
  }

  const nextConfig = {
    serverUrl: normalizedUrl,
    defaultWorkspaceId: selectedWs,
    workspaceByOrigin: nextWorkspaceByOrigin,
    quickCaptureShortcut: els.shortcutInput.value.trim(),
    autoOpenWorkbench: els.autoOpenCheckbox.checked,
    lastLoginEmail: els.emailInput?.value.trim() || currentConfig.lastLoginEmail || null,
  };
  currentConfig = await invoke('save_desktop_config', { config: nextConfig });
  els.serverUrl.value = currentConfig.serverUrl;
  els.shortcutInput.value = currentConfig.quickCaptureShortcut;
  return currentConfig;
}

async function checkReleaseUpdateNonIntrusive() {
  try {
    const info = await invoke('check_latest_release');
    if (!info || !isNewerRelease(DESKTOP_APP_VERSION, info.latestVersion)) {
      return;
    }
    const text = formatUpdateBadgeText(info.latestVersion);
    if (!text) return;
    els.updateBadge.textContent = text;
    els.updateBadge.dataset.releaseUrl = info.releaseUrl;
    els.updateBadge.classList.remove('hidden');
  } catch {
    // Silently ignore network / rate-limit / offline errors.
  }
}

els.updateBadge.addEventListener('click', () => {
  const url = els.updateBadge.dataset.releaseUrl;
  if (url) {
    invoke('open_external_url', { url }).catch(() => {});
  }
});

els.tabSettings.addEventListener('click', () => setMode('settings'));
els.tabSearch.addEventListener('click', () => setMode('search'));

document.querySelectorAll('[data-preset]').forEach((btn) => {
  btn.addEventListener('click', () => {
    els.serverUrl.value = btn.dataset.preset;
    refreshServerState(els.serverUrl.value);
  });
});

els.probeBtn.addEventListener('click', () => {
  refreshServerState(els.serverUrl.value);
});

els.workspaceSelect.addEventListener('change', async () => {
  try {
    await persistWorkspaceSelection(els.workspaceSelect.value || null);
    setFeedback('Active workspace updated for this server.', 'success');
  } catch (err) {
    setFeedback(String(err), 'error');
  }
});

els.searchWorkspaceSelect.addEventListener('change', async () => {
  try {
    await persistWorkspaceSelection(els.searchWorkspaceSelect.value || null);
    if (isValidSearchQuery(els.searchInput.value)) {
      runSearchNow();
    }
  } catch (err) {
    els.searchStatus.textContent = String(err);
    els.searchStatus.className = 'feedback-line error';
  }
});

els.searchInput.addEventListener('input', scheduleSearch);

els.searchInput.addEventListener('keydown', (event) => {
  if (event.key === 'ArrowDown' && searchHits.length > 0) {
    event.preventDefault();
    selectedHitIndex = (selectedHitIndex + 1) % searchHits.length;
    renderSearchResults();
  } else if (event.key === 'ArrowUp' && searchHits.length > 0) {
    event.preventDefault();
    selectedHitIndex = (selectedHitIndex - 1 + searchHits.length) % searchHits.length;
    renderSearchResults();
  } else if (event.key === 'Enter' && !event.isComposing) {
    if (selectedHitIndex >= 0 && searchHits[selectedHitIndex]) {
      event.preventDefault();
      openSearchHit(searchHits[selectedHitIndex]);
    }
  } else if (event.key === 'Escape') {
    event.preventDefault();
    setMode('settings');
  }
});

window.addEventListener('keydown', (event) => {
  if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault();
    setMode(activeMode === 'search' ? 'settings' : 'search');
  }
});

els.unlockBtn.addEventListener('click', async () => {
  const email = els.emailInput?.value.trim() ?? '';
  const password = els.passcodeInput.value;
  if (!email || !password) {
    setFeedback('Please enter both your email and password.', 'error');
    return;
  }
  els.unlockBtn.disabled = true;
  try {
    const serverUrl = normalizeServerUrl(els.serverUrl.value);
    await invoke('login_server', { email, password, serverUrl });
    currentConfig.lastLoginEmail = email;
    await saveConfig().catch(() => {});
    els.passcodeInput.value = '';
    setFeedback('Signed in for desktop Quick Capture & Search.', 'success');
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
    checkReleaseUpdateNonIntrusive();
  } catch (err) {
    setHealthBadge('offline', 'Init Error');
    setFeedback(String(err), 'error');
  }
}

bootstrap();
