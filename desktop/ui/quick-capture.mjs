import { matchKnowledgeNode, parseQuickCapture } from './shared/capture-parser.mjs';
import {
  buildSearchHitUrl,
  formatWorkspaceOptionLabel,
  getSearchHitTypeMeta,
  getWorkspaceScopeBadge,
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

const listen = (eventName, handler) => {
  const fn = window.__TAURI__?.event?.listen;
  if (!fn) return Promise.resolve(() => {});
  return fn(eventName, handler);
};

const els = {
  modeCaptureBtn: document.getElementById('qc-mode-capture'),
  modeSearchBtn: document.getElementById('qc-mode-search'),
  modeBadge: document.getElementById('qc-mode-badge'),
  scopeBadge: document.getElementById('qc-scope-badge'),
  workspaceSelect: document.getElementById('qc-workspace-select'),
  input: document.getElementById('capture-input'),
  previewBar: document.getElementById('preview-bar'),
  searchResults: document.getElementById('qc-search-results'),
  unlockBar: document.getElementById('qc-unlock-bar'),
  email: document.getElementById('qc-email'),
  passcode: document.getElementById('qc-passcode'),
  unlockBtn: document.getElementById('qc-unlock-btn'),
  status: document.getElementById('qc-status'),
  enterHint: document.getElementById('qc-enter-hint'),
};

let currentConfig = null;
let workspaces = [];
let activeWorkspace = null;
let knowledgeNodes = [];
let submitting = false;
let activeMode = 'capture';
let searchHits = [];
let selectedHitIndex = -1;
let searchTimer = null;
let searchSeq = 0;

function updateWorkspaceBadge() {
  if (!activeWorkspace) {
    els.scopeBadge.classList.add('hidden');
    return;
  }
  const badge = getWorkspaceScopeBadge(activeWorkspace);
  els.scopeBadge.textContent = badge.label;
  els.scopeBadge.className = `scope-badge ${badge.kind}`;
}

function populateWorkspaceSelect() {
  els.workspaceSelect.innerHTML = '';
  if (workspaces.length === 0) {
    const opt = document.createElement('option');
    opt.value = '';
    opt.textContent = 'No workspace';
    els.workspaceSelect.appendChild(opt);
    updateWorkspaceBadge();
    return;
  }

  for (const ws of workspaces) {
    const opt = document.createElement('option');
    opt.value = ws.id;
    opt.textContent = formatWorkspaceOptionLabel(ws);
    els.workspaceSelect.appendChild(opt);
  }

  if (activeWorkspace) {
    els.workspaceSelect.value = activeWorkspace.id;
  }
  updateWorkspaceBadge();
}

function setMode(mode) {
  activeMode = mode === 'search' ? 'search' : 'capture';
  const isSearch = activeMode === 'search';

  els.modeCaptureBtn.classList.toggle('active', !isSearch);
  els.modeCaptureBtn.setAttribute('aria-selected', String(!isSearch));
  els.modeSearchBtn.classList.toggle('active', isSearch);
  els.modeSearchBtn.setAttribute('aria-selected', String(isSearch));

  els.modeBadge.textContent = isSearch ? '⌘K' : 'Inbox';
  els.input.placeholder = isSearch
    ? 'Search nodes, tasks, reviews, resources...'
    : 'Capture a task... e.g. 推导 Raft 安全性证明 #分布式系统 !p1';
  els.previewBar.classList.toggle('hidden', isSearch);
  els.searchResults.classList.toggle('hidden', !isSearch);
  els.enterHint.innerHTML = isSearch
    ? '<span class="kbd">Enter</span> Open'
    : '<span class="kbd">Enter</span> Capture';

  invoke('resize_quick_capture_window', { height: isSearch ? 460 : 264 }).catch(() => {});

  if (isSearch) {
    renderSearchResults();
    if (isValidSearchQuery(els.input.value)) {
      runSearchNow();
    } else {
      els.status.textContent = activeWorkspace
        ? `Search · ${activeWorkspace.name}`
        : 'Type 1+ characters to search';
    }
  } else {
    renderPreview();
    els.status.textContent = activeWorkspace
      ? `Ready · ${activeWorkspace.name} Inbox`
      : 'Ready · sends directly to Inbox';
  }

  els.input.focus();
}

function renderPreview() {
  const parsed = parseQuickCapture(els.input.value);
  els.previewBar.innerHTML = '';

  const wsName = activeWorkspace?.name ?? 'Inbox';
  const wsPill = document.createElement('span');
  wsPill.className = 'pill';
  wsPill.textContent = `Workspace: ${wsName}`;
  els.previewBar.appendChild(wsPill);

  if (parsed.priority) {
    const prioPill = document.createElement('span');
    prioPill.className = `pill priority-${parsed.priority}`;
    prioPill.textContent = `Priority: ${parsed.priority}`;
    els.previewBar.appendChild(prioPill);
  }

  const matched = matchKnowledgeNode(parsed.tags, knowledgeNodes);
  if (matched) {
    const nodePill = document.createElement('span');
    nodePill.className = 'pill node-match';
    nodePill.textContent = `Suggested: [[${matched.name}]]`;
    els.previewBar.appendChild(nodePill);
  }

  for (const tag of parsed.tags) {
    const tagPill = document.createElement('span');
    tagPill.className = 'pill';
    tagPill.textContent = `#${tag}`;
    els.previewBar.appendChild(tagPill);
  }

  if (!parsed.priority && parsed.tags.length === 0) {
    const hint = document.createElement('span');
    hint.className = 'pill';
    hint.textContent = 'Tip: add #section or !p0 / !p1 / !p2 / !p3';
    els.previewBar.appendChild(hint);
  }
}

function renderSearchResults() {
  els.searchResults.innerHTML = '';
  if (!isValidSearchQuery(els.input.value)) {
    const empty = document.createElement('div');
    empty.className = 'search-empty';
    empty.textContent = 'Type 1+ characters to search nodes, tasks, reviews, and resources.';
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
    btn.setAttribute('role', 'option');
    btn.setAttribute('aria-selected', String(index === selectedHitIndex));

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
    const serverUrl = currentConfig?.serverUrl || 'http://localhost:8089';
    const url = buildSearchHitUrl(serverUrl, hit);
    await invoke('open_external_url', { url });
    els.status.textContent = `Opened: ${hit.label || hit.id}`;
    setTimeout(() => {
      invoke('hide_quick_capture_window').catch(() => {});
    }, 150);
  } catch (err) {
    els.status.textContent = String(err);
  }
}

async function runSearchNow() {
  const query = els.input.value;
  if (!isValidSearchQuery(query)) {
    searchHits = [];
    selectedHitIndex = -1;
    els.status.textContent = activeWorkspace
      ? `Search · ${activeWorkspace.name}`
      : 'Type 1+ characters to search';
    renderSearchResults();
    return;
  }

  if (!activeWorkspace) {
    els.status.textContent = 'No workspace available to search';
    return;
  }

  const seq = ++searchSeq;
  els.status.textContent = `Searching ${activeWorkspace.name}...`;
  try {
    const hits = await invoke('search_knowledge', {
      workspaceId: activeWorkspace.id,
      query: query.trim(),
      limit: 15,
    });
    if (seq !== searchSeq) return;
    searchHits = Array.isArray(hits) ? hits : [];
    selectedHitIndex = searchHits.length > 0 ? 0 : -1;
    els.status.textContent = `${searchHits.length} result${searchHits.length === 1 ? '' : 's'} in ${activeWorkspace.name}`;
    renderSearchResults();
  } catch (err) {
    if (seq !== searchSeq) return;
    const msg = String(err);
    if (msg.includes('UNAUTHORIZED')) {
      els.unlockBar.classList.remove('hidden');
      els.status.textContent = 'Sign in required to search';
    } else {
      els.status.textContent = msg;
    }
    searchHits = [];
    selectedHitIndex = -1;
    renderSearchResults();
  }
}

function scheduleSearch() {
  if (searchTimer) clearTimeout(searchTimer);
  searchTimer = setTimeout(() => {
    runSearchNow();
  }, 180);
}

async function selectWorkspace(workspaceId, { persist = true } = {}) {
  const next = workspaces.find((ws) => ws.id === workspaceId) ?? null;
  activeWorkspace = next;
  updateWorkspaceBadge();

  if (!next) {
    knowledgeNodes = [];
    renderPreview();
    return;
  }

  if (persist) {
    try {
      currentConfig = await invoke('set_active_workspace', { workspaceId: next.id });
    } catch {
      // keep UI responsive even if config save fails
    }
  }

  knowledgeNodes = await invoke('list_knowledge_nodes', { workspaceId: next.id }).catch(() => []);

  if (activeMode === 'search') {
    if (isValidSearchQuery(els.input.value)) {
      runSearchNow();
    } else {
      els.status.textContent = `Search · ${next.name}`;
    }
  } else {
    els.status.textContent = `Ready · ${next.name} Inbox`;
    renderPreview();
  }
}

async function refreshContext() {
  try {
    currentConfig = await invoke('get_desktop_config');
    if (els.email && !els.email.value && currentConfig.lastLoginEmail) {
      els.email.value = currentConfig.lastLoginEmail;
    }
    workspaces = await invoke('list_workspaces');
    els.unlockBar.classList.add('hidden');

    const chosen = resolveActiveWorkspace(workspaces, currentConfig, currentConfig.serverUrl);
    activeWorkspace = chosen;
    populateWorkspaceSelect();

    if (chosen) {
      knowledgeNodes = await invoke('list_knowledge_nodes', { workspaceId: chosen.id }).catch(
        () => []
      );
      els.status.textContent = activeMode === 'search'
        ? `Search · ${chosen.name}`
        : `Ready · ${chosen.name} Inbox`;
    } else {
      knowledgeNodes = [];
      els.status.textContent = 'No workspace found on server';
    }
  } catch (err) {
    const msg = String(err);
    if (msg.includes('UNAUTHORIZED')) {
      els.unlockBar.classList.remove('hidden');
      els.status.textContent = 'Sign in required — enter email and password';
    } else {
      els.status.textContent = `Connection issue: ${msg}`;
    }
  }

  if (activeMode === 'search') {
    renderSearchResults();
  } else {
    renderPreview();
  }
}

async function submitCapture() {
  if (submitting) return;
  const rawInput = els.input.value.trim();
  if (!rawInput) return;

  submitting = true;
  els.status.textContent = 'Capturing to Inbox...';

  try {
    const created = await invoke('quick_capture_to_inbox', {
      rawInput,
      workspaceId: activeWorkspace?.id ?? null,
      note: null,
    });
    const label = created.identifier ? `${created.identifier} · ${created.title}` : created.title;
    els.status.textContent = `Captured: ${label}`;
    els.input.value = '';
    renderPreview();
    setTimeout(() => {
      invoke('hide_quick_capture_window').catch(() => {});
    }, 320);
  } catch (err) {
    const msg = String(err);
    if (msg.includes('UNAUTHORIZED')) {
      els.unlockBar.classList.remove('hidden');
      els.passcode.focus();
      els.status.textContent = 'Unlock required before capturing';
    } else {
      els.status.textContent = msg;
    }
  } finally {
    submitting = false;
  }
}

async function unlockInline() {
  const email = els.email?.value.trim() ?? '';
  const password = els.passcode.value;
  if (!email || !password) {
    els.status.textContent = 'Please enter both email and password';
    return;
  }
  els.unlockBtn.disabled = true;
  try {
    await invoke('login_server', { email, password });
    els.passcode.value = '';
    els.unlockBar.classList.add('hidden');
    await refreshContext();
    els.input.focus();
  } catch (err) {
    els.status.textContent = String(err);
  } finally {
    els.unlockBtn.disabled = false;
  }
}

els.modeCaptureBtn.addEventListener('click', () => setMode('capture'));
els.modeSearchBtn.addEventListener('click', () => setMode('search'));

els.workspaceSelect.addEventListener('change', () => {
  selectWorkspace(els.workspaceSelect.value, { persist: true });
});

els.input.addEventListener('input', () => {
  if (activeMode === 'search') {
    scheduleSearch();
  } else {
    renderPreview();
  }
});

els.input.addEventListener('keydown', (event) => {
  if (activeMode === 'search') {
    if (event.key === 'ArrowDown' && searchHits.length > 0) {
      event.preventDefault();
      selectedHitIndex = (selectedHitIndex + 1) % searchHits.length;
      renderSearchResults();
      return;
    }
    if (event.key === 'ArrowUp' && searchHits.length > 0) {
      event.preventDefault();
      selectedHitIndex = (selectedHitIndex - 1 + searchHits.length) % searchHits.length;
      renderSearchResults();
      return;
    }
    if (event.key === 'Enter' && !event.isComposing) {
      event.preventDefault();
      if (selectedHitIndex >= 0 && searchHits[selectedHitIndex]) {
        openSearchHit(searchHits[selectedHitIndex]);
      } else {
        runSearchNow();
      }
      return;
    }
  } else if (event.key === 'Enter' && !event.isComposing) {
    event.preventDefault();
    submitCapture();
    return;
  }

  if (event.key === 'Escape') {
    event.preventDefault();
    invoke('hide_quick_capture_window').catch(() => {});
  }
});

els.unlockBtn.addEventListener('click', unlockInline);
els.passcode.addEventListener('keydown', (event) => {
  if (event.key === 'Enter') {
    event.preventDefault();
    unlockInline();
  } else if (event.key === 'Escape') {
    event.preventDefault();
    invoke('hide_quick_capture_window').catch(() => {});
  }
});

window.addEventListener('keydown', (event) => {
  if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault();
    setMode(activeMode === 'search' ? 'capture' : 'search');
  } else if (event.key === 'Escape') {
    invoke('hide_quick_capture_window').catch(() => {});
  }
});

listen('quick-capture:opened', () => {
  els.input.focus();
  els.input.select();
  refreshContext();
});

renderPreview();
refreshContext();
