import test from 'node:test';
import assert from 'node:assert/strict';
import {
  DESKTOP_APP_VERSION,
  buildSearchHitUrl,
  canonicalOrigin,
  compareSemver,
  formatUpdateBadgeText,
  formatWorkspaceOptionLabel,
  getPersistedWorkspaceId,
  getSearchHitTypeMeta,
  getWorkspaceScopeBadge,
  isNewerRelease,
  isTeamWorkspace,
  isValidSearchQuery,
  parseSemverStrict,
  resolveActiveWorkspace,
} from '../ui/shared/desktop-helpers.mjs';

test('DESKTOP_APP_VERSION is aligned to 3.7.0', () => {
  assert.equal(DESKTOP_APP_VERSION, '3.7.0');
});

test('parseSemverStrict parses stable semver and rejects prereleases or malformed strings', () => {
  assert.deepEqual(parseSemverStrict('3.7.0'), { major: 3, minor: 7, patch: 0 });
  assert.deepEqual(parseSemverStrict('v3.8.12'), { major: 3, minor: 8, patch: 12 });
  assert.deepEqual(parseSemverStrict(' V10.0.1 '), { major: 10, minor: 0, patch: 1 });

  assert.equal(parseSemverStrict('v3.8.0-rc.1'), null);
  assert.equal(parseSemverStrict('3.7.0+build.1'), null);
  assert.equal(parseSemverStrict('03.7.0'), null);
  assert.equal(parseSemverStrict('3.7'), null);
  assert.equal(parseSemverStrict('latest'), null);
  assert.equal(parseSemverStrict(null), null);
});

test('compareSemver and isNewerRelease enforce strict semver ordering', () => {
  assert.equal(compareSemver('3.7.0', '3.7.0'), 0);
  assert.equal(compareSemver('v3.7.1', '3.7.0'), 1);
  assert.equal(compareSemver('3.6.9', '3.7.0'), -1);
  assert.equal(compareSemver('3.7.0', 'invalid'), null);

  assert.equal(isNewerRelease('3.7.0', 'v3.7.1'), true);
  assert.equal(isNewerRelease('3.7.0', '3.8.0'), true);
  assert.equal(isNewerRelease('3.7.0', '4.0.0'), true);
  assert.equal(isNewerRelease('3.7.0', '3.7.0'), false);
  assert.equal(isNewerRelease('3.7.0', 'v3.6.99'), false);
  assert.equal(isNewerRelease('3.7.0', 'v3.8.0-beta.1'), false);
  assert.equal(formatUpdateBadgeText('v3.8.0'), '发现新版本 v3.8.0 → 前往下载');
  assert.equal(formatUpdateBadgeText('bad'), '');
});

test('workspace team/personal formatting displays team label and issue prefix cleanly', () => {
  const personalWs = { id: 'ws-1', name: 'Personal Knowledge', issuePrefix: 'PER', teamId: null };
  const teamWithName = {
    id: 'ws-2',
    name: 'Distributed Systems',
    issuePrefix: 'SYS',
    teamId: 'team-1',
    teamName: 'Core Lab',
  };
  const teamWithoutName = {
    id: 'ws-3',
    name: 'Shared Notes',
    issuePrefix: null,
    teamId: 'team-2',
    teamName: '',
  };

  assert.equal(isTeamWorkspace(personalWs), false);
  assert.equal(isTeamWorkspace(teamWithName), true);

  assert.deepEqual(getWorkspaceScopeBadge(personalWs), { kind: 'personal', label: 'Personal' });
  assert.deepEqual(getWorkspaceScopeBadge(teamWithName), { kind: 'team', label: 'Team · Core Lab' });
  assert.deepEqual(getWorkspaceScopeBadge(teamWithoutName), { kind: 'team', label: 'Team' });

  assert.equal(formatWorkspaceOptionLabel(personalWs), '[Personal] Personal Knowledge (PER)');
  assert.equal(formatWorkspaceOptionLabel(teamWithName), '[Team · Core Lab] Distributed Systems (SYS)');
  assert.equal(formatWorkspaceOptionLabel(teamWithoutName), '[Team] Shared Notes');
});

test('per-origin workspace resolution isolates selections across different server origins', () => {
  assert.equal(canonicalOrigin('http://localhost:8089/subpath/'), 'http://localhost:8089');
  assert.equal(canonicalOrigin('https://learning.example.com:443/'), 'https://learning.example.com');

  const config = {
    serverUrl: 'http://localhost:8089',
    defaultWorkspaceId: 'ws-local-fallback',
    workspaceByOrigin: {
      'http://localhost:8089': 'ws-local',
      'https://learning.example.com': 'ws-team',
    },
  };

  const workspaces = [
    { id: 'ws-first', name: 'First' },
    { id: 'ws-local', name: 'Local' },
    { id: 'ws-team', name: 'Team', teamId: 'team-1' },
  ];

  assert.equal(getPersistedWorkspaceId(config, 'http://localhost:8089/'), 'ws-local');
  assert.equal(getPersistedWorkspaceId(config, 'https://learning.example.com:443'), 'ws-team');
  assert.equal(getPersistedWorkspaceId(config, 'http://localhost:8080'), null);

  assert.equal(resolveActiveWorkspace(workspaces, config, 'http://localhost:8089')?.id, 'ws-local');
  assert.equal(resolveActiveWorkspace(workspaces, config, 'https://learning.example.com')?.id, 'ws-team');
  assert.equal(resolveActiveWorkspace(workspaces, config, 'http://localhost:8080')?.id, 'ws-first');
});

test('isValidSearchQuery handles CJK, symbols, and blank strings', () => {
  assert.equal(isValidSearchQuery(''), false);
  assert.equal(isValidSearchQuery('   \t\n '), false);
  assert.equal(isValidSearchQuery('图'), true);
  assert.equal(isValidSearchQuery('C++'), true);
  assert.equal(isValidSearchQuery(' # '), true);
});

test('buildSearchHitUrl builds browser target URLs for node, task, review, and resource hits', () => {
  const base = 'https://learning.example.com///';

  assert.equal(
    buildSearchHitUrl(base, { type: 'node', id: 'node-123', label: 'Raft' }),
    'https://learning.example.com/nodes/node-123'
  );
  assert.equal(
    buildSearchHitUrl(base, { type: 'task', id: 'task-456', nodeId: 'node-123', label: 'Implement Log' }),
    'https://learning.example.com/my-tasks?task=task-456'
  );
  assert.equal(
    buildSearchHitUrl(base, { type: 'review', id: 'rev-1', nodeId: 'node-789', label: 'Weekly Review' }),
    'https://learning.example.com/nodes/node-789'
  );
  assert.equal(
    buildSearchHitUrl(base, { type: 'resource', id: 'res-1', nodeId: null, url: 'https://raft.github.io/raft.pdf' }),
    'https://raft.github.io/raft.pdf'
  );
  assert.equal(
    buildSearchHitUrl(base, { type: 'resource', id: 'res-2', nodeId: 'node-99', url: 'https://raft.github.io/raft.pdf' }),
    'https://learning.example.com/nodes/node-99'
  );

  assert.deepEqual(getSearchHitTypeMeta('node'), { type: 'node', label: 'Node', className: 'hit-type-node' });
  assert.deepEqual(getSearchHitTypeMeta('task'), { type: 'task', label: 'Task', className: 'hit-type-task' });
  assert.deepEqual(getSearchHitTypeMeta('review'), { type: 'review', label: 'Review', className: 'hit-type-review' });
  assert.deepEqual(getSearchHitTypeMeta('resource'), { type: 'resource', label: 'Resource', className: 'hit-type-resource' });

  assert.throws(
    () => buildSearchHitUrl('javascript:alert(1)', { type: 'node', id: '1' }),
    /Unsupported URL scheme/i
  );
});
