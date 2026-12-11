import { matchKnowledgeNode, parseQuickCapture } from './shared/capture-parser.mjs';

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
  input: document.getElementById('capture-input'),
  previewBar: document.getElementById('preview-bar'),
  unlockBar: document.getElementById('qc-unlock-bar'),
  email: document.getElementById('qc-email'),
  passcode: document.getElementById('qc-passcode'),
  unlockBtn: document.getElementById('qc-unlock-btn'),
  status: document.getElementById('qc-status'),
};

let activeWorkspaceId = null;
let activeWorkspaceName = 'Inbox';
let knowledgeNodes = [];
let submitting = false;

function renderPreview() {
  const parsed = parseQuickCapture(els.input.value);
  els.previewBar.innerHTML = '';

  const wsPill = document.createElement('span');
  wsPill.className = 'pill';
  wsPill.textContent = `Workspace: ${activeWorkspaceName}`;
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

async function refreshContext() {
  try {
    const config = await invoke('get_desktop_config');
    if (els.email && !els.email.value && config.lastLoginEmail) {
      els.email.value = config.lastLoginEmail;
    }
    const workspaces = await invoke('list_workspaces');
    els.unlockBar.classList.add('hidden');

    const chosen =
      workspaces.find((ws) => ws.id === config.defaultWorkspaceId) ?? workspaces[0] ?? null;

    if (chosen) {
      activeWorkspaceId = chosen.id;
      activeWorkspaceName = chosen.name;
      knowledgeNodes = await invoke('list_knowledge_nodes', { workspaceId: chosen.id }).catch(
        () => []
      );
      els.status.textContent = `Ready · ${chosen.name} Inbox`;
    } else {
      activeWorkspaceId = null;
      activeWorkspaceName = 'No workspace';
      knowledgeNodes = [];
      els.status.textContent = 'No workspace found on server';
    }
  } catch (err) {
    const msg = String(err);
    if (msg.includes('UNAUTHORIZED')) {
      els.unlockBar.classList.remove('hidden');
      els.status.textContent = 'Owner session locked — enter passcode to unlock';
    } else {
      els.status.textContent = `Connection issue: ${msg}`;
    }
  }
  renderPreview();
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
      workspaceId: activeWorkspaceId,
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
  const passcode = els.passcode.value;
  if (!passcode) return;
  els.unlockBtn.disabled = true;
  try {
    if (email) {
      await invoke('login_server', { email, password: passcode });
    } else {
      await invoke('unlock_server', { passcode });
    }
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

els.input.addEventListener('input', renderPreview);

els.input.addEventListener('keydown', (event) => {
  if (event.key === 'Enter' && !event.isComposing) {
    event.preventDefault();
    submitCapture();
  } else if (event.key === 'Escape') {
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
  if (event.key === 'Escape') {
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
