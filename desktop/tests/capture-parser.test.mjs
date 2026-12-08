import test from 'node:test';
import assert from 'node:assert/strict';
import {
  matchKnowledgeNode,
  normalizeServerUrl,
  parseQuickCapture,
} from '../ui/shared/capture-parser.mjs';

test('parseQuickCapture extracts CJK section tags and priority aliases', () => {
  const parsed = parseQuickCapture('推导 Raft 日志复制安全性证明 #分布式系统 !p1');
  assert.deepEqual(parsed, {
    title: '推导 Raft 日志复制安全性证明',
    priority: 'high',
    tags: ['分布式系统'],
  });
});

test('parseQuickCapture supports all priority aliases and deduplicates tags', () => {
  assert.equal(parseQuickCapture('补齐红黑树旋转边界单测 !urgent').priority, 'urgent');
  assert.equal(parseQuickCapture('整理笔记 !p0').priority, 'urgent');
  assert.equal(parseQuickCapture('复习内存模型 !p2').priority, 'medium');
  assert.equal(parseQuickCapture('顺手看一眼 !p3').priority, 'low');

  const multi = parseQuickCapture('Hello! #Rust #rust #Systems !unknown');
  assert.equal(multi.title, 'Hello! !unknown');
  assert.equal(multi.priority, null);
  assert.deepEqual(multi.tags, ['Rust', 'Systems']);
});

test('matchKnowledgeNode prefers exact, then prefix, then substring match', () => {
  const nodes = [
    { id: '1', name: '分布式系统原理' },
    { id: '2', name: '分布式系统' },
    { id: '3', name: 'Rust 异步运行时' },
  ];

  assert.equal(matchKnowledgeNode(['分布式系统'], nodes)?.id, '2');
  assert.equal(matchKnowledgeNode(['异步'], nodes)?.id, '3');
  assert.equal(matchKnowledgeNode(['编译原理'], nodes), null);
});

test('normalizeServerUrl allows http/https and rejects unsafe schemes or credentials', () => {
  assert.equal(normalizeServerUrl(' http://localhost:8089/ '), 'http://localhost:8089');
  assert.equal(normalizeServerUrl('https://example.com///'), 'https://example.com');

  assert.throws(() => normalizeServerUrl(''), /empty/i);
  assert.throws(() => normalizeServerUrl('javascript:alert(1)'), /Unsupported URL scheme/i);
  assert.throws(() => normalizeServerUrl('file:///etc/passwd'), /Unsupported URL scheme/i);
  assert.throws(() => normalizeServerUrl('https://user:pass@example.com'), /credentials/i);
  assert.throws(() => normalizeServerUrl('https://example.com?x=1'), /query/i);
});
