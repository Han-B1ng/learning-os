import { normalizeServerUrl } from './capture-parser.mjs';

export const DESKTOP_APP_VERSION = '3.7.0';

const STRICT_SEMVER_RE = /^[vV]?(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$/;

/**
 * Strictly parses a stable MAJOR.MINOR.PATCH version string (optional leading `v`/`V`).
 * Rejects prereleases, build metadata, leading zeros, or malformed strings.
 */
export function parseSemverStrict(raw) {
  if (typeof raw !== 'string') return null;
  const match = raw.trim().match(STRICT_SEMVER_RE);
  if (!match) return null;
  return {
    major: Number(match[1]),
    minor: Number(match[2]),
    patch: Number(match[3]),
  };
}

/**
 * Compares two strict semver strings.
 * Returns -1 if a < b, 0 if equal, 1 if a > b, or null if either input is invalid.
 */
export function compareSemver(a, b) {
  const pa = parseSemverStrict(a);
  const pb = parseSemverStrict(b);
  if (!pa || !pb) return null;

  if (pa.major !== pb.major) return pa.major > pb.major ? 1 : -1;
  if (pa.minor !== pb.minor) return pa.minor > pb.minor ? 1 : -1;
  if (pa.patch !== pb.patch) return pa.patch > pb.patch ? 1 : -1;
  return 0;
}

/**
 * Returns true if `candidateTag` is a strictly higher stable semver than `currentVersion`.
 */
export function isNewerRelease(currentVersion, candidateTag) {
  const cmp = compareSemver(candidateTag, currentVersion);
  return cmp === 1;
}

/**
 * Formats the subtle Launcher release update badge text.
 */
export function formatUpdateBadgeText(latestVersion) {
  const parsed = parseSemverStrict(String(latestVersion ?? ''));
  if (!parsed) return '';
  return `发现新版本 v${parsed.major}.${parsed.minor}.${parsed.patch} → 前往下载`;
}

/**
 * Computes the canonical RFC 6454 origin (`scheme://host[:port]`) for a validated server URL.
 */
export function canonicalOrigin(serverUrl) {
  const normalized = normalizeServerUrl(serverUrl);
  return new URL(normalized).origin;
}

/**
 * Returns true when a workspace belongs to a team (`teamId` is non-empty).
 */
export function isTeamWorkspace(workspace) {
  return Boolean(workspace && typeof workspace.teamId === 'string' && workspace.teamId.trim().length > 0);
}

/**
 * Returns a structured Personal vs Team scope badge descriptor for a workspace.
 */
export function getWorkspaceScopeBadge(workspace) {
  if (isTeamWorkspace(workspace)) {
    const teamName = typeof workspace.teamName === 'string' ? workspace.teamName.trim() : '';
    return {
      kind: 'team',
      label: teamName ? `Team · ${teamName}` : 'Team',
    };
  }
  return {
    kind: 'personal',
    label: 'Personal',
  };
}

/**
 * Formats a workspace `<option>` label showing Personal vs Team scope and optional issuePrefix.
 */
export function formatWorkspaceOptionLabel(workspace) {
  if (!workspace) return '';
  const scope = getWorkspaceScopeBadge(workspace);
  const name = String(workspace.name ?? '').trim() || 'Untitled Workspace';
  const prefix = typeof workspace.issuePrefix === 'string' && workspace.issuePrefix.trim()
    ? ` (${workspace.issuePrefix.trim()})`
    : '';
  return `[${scope.label}] ${name}${prefix}`;
}

/**
 * Resolves the persisted workspace ID for a given server URL from desktop config,
 * falling back to `defaultWorkspaceId` only if the origin matches `config.serverUrl`.
 */
export function getPersistedWorkspaceId(config, serverUrl) {
  if (!config) return null;
  let targetOrigin;
  try {
    targetOrigin = canonicalOrigin(serverUrl ?? config.serverUrl);
  } catch {
    return null;
  }

  const byOrigin = config.workspaceByOrigin;
  if (byOrigin && typeof byOrigin === 'object') {
    const saved = byOrigin[targetOrigin];
    if (typeof saved === 'string' && saved.trim()) {
      return saved.trim();
    }
  }

  try {
    if (config.serverUrl && canonicalOrigin(config.serverUrl) === targetOrigin) {
      if (typeof config.defaultWorkspaceId === 'string' && config.defaultWorkspaceId.trim()) {
        return config.defaultWorkspaceId.trim();
      }
    }
  } catch {
    // ignore malformed config.serverUrl
  }

  return null;
}

/**
 * Resolves the active workspace object from the server's workspace list using per-origin config.
 */
export function resolveActiveWorkspace(workspaces, config, serverUrl) {
  if (!Array.isArray(workspaces) || workspaces.length === 0) {
    return null;
  }
  const savedId = getPersistedWorkspaceId(config, serverUrl);
  if (savedId) {
    const match = workspaces.find((ws) => ws.id === savedId);
    if (match) return match;
  }
  return workspaces[0];
}

/**
 * Returns true when a search query contains at least 1 non-blank character (CJK/symbol safe).
 */
export function isValidSearchQuery(rawQuery) {
  return String(rawQuery ?? '').trim().length >= 1;
}

const HIT_TYPE_META = {
  node: { type: 'node', label: 'Node', className: 'hit-type-node' },
  task: { type: 'task', label: 'Task', className: 'hit-type-task' },
  review: { type: 'review', label: 'Review', className: 'hit-type-review' },
  resource: { type: 'resource', label: 'Resource', className: 'hit-type-resource' },
};

export function getSearchHitTypeMeta(rawType) {
  const key = String(rawType ?? '').toLowerCase();
  return HIT_TYPE_META[key] ?? { type: key || 'item', label: rawType || 'Item', className: 'hit-type-node' };
}

/**
 * Builds the browser target URL for a V3.6 knowledge search hit.
 * - task -> `{serverUrl}/my-tasks?task={id}`
 * - node -> `{serverUrl}/nodes/{id}`
 * - review / resource -> `{serverUrl}/nodes/{nodeId}` (or task/external fallback)
 */
export function buildSearchHitUrl(serverUrl, hit) {
  if (!hit || typeof hit !== 'object') {
    throw new Error('Search hit is required');
  }
  const base = normalizeServerUrl(serverUrl);
  const type = String(hit.type ?? '').toLowerCase();

  if (type === 'task') {
    const taskId = String(hit.taskId ?? hit.id ?? '').trim();
    if (!taskId) throw new Error('Task hit is missing id');
    return `${base}/my-tasks?task=${encodeURIComponent(taskId)}`;
  }

  if (type === 'node') {
    const nodeId = String(hit.nodeId ?? hit.id ?? '').trim();
    if (!nodeId) throw new Error('Node hit is missing id');
    return `${base}/nodes/${encodeURIComponent(nodeId)}`;
  }

  if (hit.nodeId && String(hit.nodeId).trim()) {
    return `${base}/nodes/${encodeURIComponent(String(hit.nodeId).trim())}`;
  }

  if (hit.taskId && String(hit.taskId).trim()) {
    return `${base}/my-tasks?task=${encodeURIComponent(String(hit.taskId).trim())}`;
  }

  if (typeof hit.url === 'string' && /^https?:\/\//i.test(hit.url.trim())) {
    return hit.url.trim();
  }

  const fallbackId = String(hit.id ?? '').trim();
  if (!fallbackId) {
    return base;
  }
  return `${base}/nodes/${encodeURIComponent(fallbackId)}`;
}
