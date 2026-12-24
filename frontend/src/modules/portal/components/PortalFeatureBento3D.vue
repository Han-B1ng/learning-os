<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'

const props = withDefaults(
  defineProps<{
    isUnlocked?: boolean
  }>(),
  {
    isUnlocked: false,
  },
)

const workbenchTo = computed(() => (props.isUnlocked ? '/' : '/register'))
const feynmanTo = computed(() => (props.isUnlocked ? '/docs/auth' : '/register'))
const planningTo = computed(() => (props.isUnlocked ? '/planning' : '/register'))
const teamSpaceTo = computed(() => (props.isUnlocked ? '/settings' : '/register'))

const desktopReleaseUrl = 'https://github.com/Han-B1ng/learning-os/releases/latest'

const checklistItems = [
  { label: 'Raft §5.4 领导人完备性', checked: true },
  { label: 'LSM-Tree Compaction', checked: true },
  { label: 'WAL 崩溃恢复', checked: true },
  { label: 'B+Tree Latch Crabbing', checked: false },
  { label: '自动排期 +14d', checked: false },
] as const
</script>

<template>
  <div class="b3d-root" data-testid="portal-feature-bento-3d">
    <!-- Clean Editorial Header -->
    <header class="b3d-header">
      <h2 class="b3d-title">The new Learning OS</h2>
      <p class="b3d-lead">
        从灵光捕获到知识图谱沉淀，原生 AI 协同闭环。
        <RouterLink to="/docs" class="b3d-lead-link">V3.7 更新概览 →</RouterLink>
      </p>
    </header>

    <!-- Asymmetric 2-Row × 3-Column Architectural Grid -->
    <div class="b3d-grid">
      <!-- ROW 1: 2fr / 1fr / 1fr -->
      <div class="b3d-row b3d-row-top">
        <!-- 1. Knowledge Workbench (2fr) -->
        <article class="b3d-card b3d-card-wide" data-card="workbench">
          <div class="b3d-stage" aria-hidden="true">
            <div class="b3d-scene b3d-scene-workbench">
              <div class="wb-shell">
                <div class="wb-pane-left">
                  <div class="wb-topbar">
                    <span class="wb-dot-logo" />
                    <span class="wb-title">Workbench</span>
                    <span class="wb-tools">⌘K · +</span>
                  </div>
                  <ul class="wb-tree">
                    <li class="wb-item wb-item-dim">
                      <span class="wb-node-dot wb-dot-blue" />
                      <span>分布式系统</span>
                      <span class="wb-tag">12</span>
                    </li>
                    <li class="wb-item wb-item-dim">
                      <span class="wb-node-dot wb-dot-muted" />
                      <span>存储引擎 LSM</span>
                    </li>
                    <li class="wb-item wb-item-dim">
                      <span class="wb-node-dot wb-dot-muted" />
                      <span>网络协议 TCP</span>
                    </li>
                    <li class="wb-item wb-item-focus">
                      <span class="wb-focus-badge">§</span>
                      <span class="wb-focus-text">Raft 共识协议 · Fix Figure 8</span>
                      <span class="wb-focus-status">
                        <i class="wb-live-dot" />
                        +14d
                      </span>
                    </li>
                    <li class="wb-item wb-item-dim">
                      <span class="wb-node-dot wb-dot-warn" />
                      <span>WAL 崩溃恢复</span>
                    </li>
                  </ul>
                </div>

                <div class="wb-pane-right">
                  <div class="wb-feed-meta">Synced 2m ago · SSE live</div>
                  <div class="wb-feed-line wb-feed-strong">已更新 Raft §5.4 领导人完备性反证法推导</div>
                  <div class="wb-feed-line">Linked 3 sub-nodes · Mastery: Solid</div>
                  <div class="wb-feed-code">los_mcp_update_node("raft-fig8", "solid")</div>
                  <div class="wb-feed-line">Graph edges recomputed in 4ms</div>
                </div>
              </div>
            </div>
            <div class="b3d-vignette" />
          </div>

          <footer class="b3d-footer">
            <h3 class="b3d-card-title">Knowledge Workbench</h3>
            <p class="b3d-card-sub">知识树与工程图谱工作台</p>
            <div class="b3d-actions">
              <RouterLink :to="workbenchTo" class="b3d-pill-btn">进入工作台</RouterLink>
              <a href="#stage" class="b3d-link-muted">了解更多</a>
            </div>
          </footer>
        </article>

        <!-- 2. MCP & Official Skill (1fr) -->
        <article class="b3d-card" data-card="mcp">
          <div class="b3d-stage" aria-hidden="true">
            <div class="b3d-scene b3d-scene-mcp">
              <div class="mcp-bg-panel">
                <div class="mcp-bg-row">
                  <span class="mcp-bg-chip">▷ MCP</span>
                  <span class="mcp-bg-muted">workspace/main</span>
                </div>
                <div class="mcp-bg-row">
                  <span class="mcp-bg-muted">Transport</span>
                  <span>Streamable HTTP</span>
                </div>
                <div class="mcp-bg-row">
                  <span class="mcp-bg-muted">Scope</span>
                  <span>Read / Write</span>
                </div>
                <div class="mcp-bg-row">
                  <span class="mcp-bg-muted">Token</span>
                  <span>los_mcp_••••</span>
                </div>
              </div>

              <div class="mcp-popover b3d-float">
                <div class="mcp-pop-group">AI Clients</div>
                <div class="mcp-pop-item mcp-pop-active">
                  <span class="mcp-play">▷</span>
                  <span>Claude Code</span>
                  <span class="mcp-check">✓</span>
                </div>
                <div class="mcp-pop-item">
                  <span class="mcp-bullet" />
                  <span>Codex (GPT-6.2)</span>
                </div>
                <div class="mcp-pop-divider" />
                <div class="mcp-pop-group">Local</div>
                <div class="mcp-pop-item">
                  <span class="mcp-bullet" />
                  <span>Cursor</span>
                </div>
                <div class="mcp-pop-foot">
                  <i class="mcp-foot-dot" />
                  <span>los_mcp_* · 31 Tools</span>
                </div>
              </div>
            </div>
            <div class="b3d-vignette" />
          </div>

          <footer class="b3d-footer">
            <h3 class="b3d-card-title">MCP &amp; Official Skill</h3>
            <p class="b3d-card-sub">AI Agent 原生接入</p>
            <div class="b3d-actions">
              <RouterLink to="/docs/mcp" class="b3d-pill-btn">一键配置</RouterLink>
              <RouterLink to="/docs/mcp" class="b3d-link-muted">了解更多</RouterLink>
            </div>
          </footer>
        </article>

        <!-- 3. Feynman Review (1fr) -->
        <article class="b3d-card" data-card="feynman">
          <div class="b3d-stage" aria-hidden="true">
            <div class="b3d-scene b3d-scene-feynman">
              <div class="feyn-bg-doc">
                <p>If a log entry is committed in a given term, then that entry will be present in the logs of the leaders for all higher-numbered terms.</p>
                <p>Wait — why can't a leader commit an entry from a previous term directly by counting replicas?</p>
                <p>Figure 8 counterexample demonstrates safety violation unless current-term entry is replicated.</p>
              </div>

              <div class="feyn-code-card b3d-float">
                <div class="feyn-code-head">
                  <span class="feyn-file">RaftSafety.md · §5.4</span>
                  <span class="feyn-badge">Solid · +14d ✓</span>
                </div>
                <div class="feyn-code-body">
                  <div class="feyn-line">
                    <span class="feyn-ln">86</span>
                    <code>term(candidate) &gt;= lastTerm</code>
                  </div>
                  <div class="feyn-line feyn-line-del">
                    <span class="feyn-ln">87</span>
                    <code>- commitOldTermByMajority()</code>
                  </div>
                  <div class="feyn-line feyn-line-add">
                    <span class="feyn-ln">88</span>
                    <code>+ commitCurrentTermFirst()</code>
                  </div>
                  <div class="feyn-line">
                    <span class="feyn-ln">89</span>
                    <code>return invariant.holds</code>
                  </div>
                </div>
              </div>
            </div>
            <div class="b3d-vignette" />
          </div>

          <footer class="b3d-footer">
            <h3 class="b3d-card-title">Feynman Review</h3>
            <p class="b3d-card-sub">费曼复述与遗忘曲线</p>
            <div class="b3d-actions">
              <RouterLink :to="feynmanTo" class="b3d-pill-btn">查看排期</RouterLink>
              <RouterLink to="/docs" class="b3d-link-muted">了解更多</RouterLink>
            </div>
          </footer>
        </article>
      </div>

      <!-- ROW 2: 1fr / 1fr / 2fr -->
      <div class="b3d-row b3d-row-bottom">
        <!-- 4. Quick Capture & ⌘K (1fr) -->
        <article class="b3d-card" data-card="capture">
          <div class="b3d-stage" aria-hidden="true">
            <div class="b3d-scene b3d-scene-capture">
              <div class="cap-inbox">
                <div class="cap-row">
                  <span class="cap-dot cap-dot-ok" />
                  <span class="cap-id">INB-14</span>
                  <span class="cap-age">2m ago</span>
                </div>
                <div class="cap-row">
                  <span class="cap-dot cap-dot-warn" />
                  <span class="cap-id">SYS-09</span>
                  <span class="cap-age">1h ago</span>
                </div>
                <div class="cap-row">
                  <span class="cap-dot cap-dot-info" />
                  <span class="cap-id">REV-21</span>
                  <span class="cap-age">3h ago</span>
                </div>
                <div class="cap-row">
                  <span class="cap-dot cap-dot-muted" />
                  <span class="cap-id">NET-07</span>
                  <span class="cap-age">1d ago</span>
                </div>
              </div>

              <div class="cap-quote-card b3d-float">
                <p class="cap-quote-text">
                  “Leader 绝不直接提交前任任期日志，须借由当前任期日志间接触发提交。”
                </p>
                <div class="cap-quote-foot">
                  <span class="cap-kbd-pill">Desktop ⌘⇧Space / Web ⌘K</span>
                </div>
              </div>
            </div>
            <div class="b3d-vignette" />
          </div>

          <footer class="b3d-footer">
            <h3 class="b3d-card-title">Quick Capture &amp; ⌘K</h3>
            <p class="b3d-card-sub">全局捕获与全文检索</p>
            <div class="b3d-actions">
              <a
                :href="desktopReleaseUrl"
                target="_blank"
                rel="noopener noreferrer"
                class="b3d-pill-btn"
              >
                下载桌面端
              </a>
              <RouterLink to="/docs/self-hosting" class="b3d-link-muted">了解更多</RouterLink>
            </div>
          </footer>
        </article>

        <!-- 5. Cycles & Digest (1fr) -->
        <article class="b3d-card" data-card="cycles">
          <div class="b3d-stage" aria-hidden="true">
            <div class="b3d-scene b3d-scene-cycles">
              <div class="cyc-bg-bar">
                <span class="cyc-bg-pill">Cycle 14 · Active</span>
                <span class="cyc-bg-pill">Auto Digest</span>
              </div>

              <div class="cyc-popover b3d-float">
                <div class="cyc-pop-head">
                  <span class="cyc-pop-title">Digest Queue</span>
                  <span class="cyc-switch" />
                </div>
                <ul class="cyc-list">
                  <li
                    v-for="item in checklistItems"
                    :key="item.label"
                    class="cyc-item"
                    :class="{ 'is-checked': item.checked }"
                  >
                    <span class="cyc-box">{{ item.checked ? '✓' : '' }}</span>
                    <span class="cyc-label">{{ item.label }}</span>
                  </li>
                </ul>
              </div>
            </div>
            <div class="b3d-vignette" />
          </div>

          <footer class="b3d-footer">
            <h3 class="b3d-card-title">Cycles &amp; Digest</h3>
            <p class="b3d-card-sub">周期推进与自动温习队列</p>
            <div class="b3d-actions">
              <RouterLink :to="planningTo" class="b3d-pill-btn">开始规划</RouterLink>
              <a href="#stage" class="b3d-link-muted">了解更多</a>
            </div>
          </footer>
        </article>

        <!-- 6. Teams & Markdown Vault (2fr) -->
        <article class="b3d-card b3d-card-wide" data-card="teams">
          <div class="b3d-stage" aria-hidden="true">
            <div class="b3d-scene b3d-scene-teams">
              <div class="team-doc">
                <p class="team-intro">
                  Shared knowledge nodes stay bi-directionally synced with local Obsidian vaults and team roles.
                </p>

                <div class="team-table">
                  <div class="team-tr team-thead">
                    <span>What happens / Node</span>
                    <span>Status</span>
                    <span>Role</span>
                  </div>
                  <div class="team-tr team-row-active">
                    <span class="team-cell-selected">
                      <span class="team-cursor-pill">Han_B1ng</span>
                      Raft 共识 · synced
                    </span>
                    <span><i class="team-status-chip team-status-ok">confirmed</i></span>
                    <span class="team-role">Owner</span>
                  </div>
                  <div class="team-tr">
                    <span>LSM 存储引擎</span>
                    <span><i class="team-status-chip">syncing</i></span>
                    <span class="team-role">Editor</span>
                  </div>
                  <div class="team-tr">
                    <span>TCP 拥塞控制</span>
                    <span><i class="team-status-chip">solid</i></span>
                    <span class="team-role">Reviewer</span>
                  </div>
                </div>

                <div class="team-yaml b3d-float">
                  <div class="team-yaml-highlight">
                    <span>frontmatter: solid · export.zip ↔ import</span>
                    <span class="team-yaml-caret" />
                  </div>
                  <div class="team-yaml-sub">vault_sync: "obsidian://learning-os/raft.md"</div>
                </div>
              </div>
            </div>
            <div class="b3d-vignette" />
          </div>

          <footer class="b3d-footer">
            <h3 class="b3d-card-title">Teams &amp; Markdown Vault</h3>
            <p class="b3d-card-sub">团队协作与 Obsidian 双向同步</p>
            <div class="b3d-actions">
              <RouterLink :to="teamSpaceTo" class="b3d-pill-btn">创建空间</RouterLink>
              <RouterLink to="/docs/api" class="b3d-link-muted">导入导出</RouterLink>
            </div>
          </footer>
        </article>
      </div>
    </div>
  </div>
</template>

<style scoped>
/* ============================================================================
   The new Learning OS — 2×3 Asymmetric 3D Isometric Showcase Grid
   95% Obsidian Monochrome + 5% Razor-Sharp Semantic Glow
   ============================================================================ */

.b3d-root {
  /* Dark theme stage tokens (default obsidian floor) */
  --b3d-stage-bg: #07080a;
  --b3d-stage-border: rgba(255, 255, 255, 0.06);
  --b3d-stage-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.04);
  --b3d-panel-bg: #111318;
  --b3d-panel-elevated: #171a22;
  --b3d-panel-border: rgba(255, 255, 255, 0.11);
  --b3d-rim: inset 0 1px 0 rgba(255, 255, 255, 0.14);
  --b3d-float-shadow: 0 20px 44px rgba(0, 0, 0, 0.78), 0 4px 12px rgba(0, 0, 0, 0.55);
  --b3d-ink: #eceef2;
  --b3d-ink-dim: #8b909d;
  --b3d-ink-faint: #5b606e;
  --b3d-accent-indigo: #6366f1;
  --b3d-accent-blue: #60a5fa;
  --b3d-accent-cyan: #38bdf8;
  --b3d-accent-emerald: #34d399;
  --b3d-accent-danger: #f87171;
  --b3d-accent-warn: #fbbf24;
  --b3d-ease: cubic-bezier(0.16, 1, 0.3, 1);
}

:global(.portal-shell[data-portal-theme='light']) .b3d-root {
  /* Refined warm-stone slate recessed stage in light mode */
  --b3d-stage-bg: #16181e;
  --b3d-stage-border: rgba(22, 23, 27, 0.16);
  --b3d-stage-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.08), 0 8px 24px rgba(24, 26, 32, 0.1);
  --b3d-panel-bg: #1d2028;
  --b3d-panel-elevated: #232732;
  --b3d-panel-border: rgba(255, 255, 255, 0.13);
  --b3d-float-shadow: 0 18px 38px rgba(8, 10, 14, 0.62), 0 4px 12px rgba(8, 10, 14, 0.4);
}

/* EDITORIAL HEADER */
.b3d-header {
  padding-bottom: 22px;
  border-bottom: 1px solid var(--p-line);
}

.b3d-title {
  margin: 0;
  font-size: clamp(22px, 2.6vw, 28px);
  font-weight: 620;
  letter-spacing: -0.025em;
  line-height: 1.2;
  color: var(--p-text);
}

.b3d-lead {
  margin: 7px 0 0;
  font-size: 13.5px;
  line-height: 1.6;
  color: var(--p-muted);
}

.b3d-lead-link {
  margin-left: 6px;
  color: var(--p-text);
  text-decoration: underline;
  text-decoration-color: var(--p-line-strong);
  text-underline-offset: 4px;
  transition: text-decoration-color 0.2s ease, opacity 0.2s ease;
}

.b3d-lead-link:hover {
  text-decoration-color: var(--p-text);
}

/* ASYMMETRIC ARCHITECTURAL GRID */
.b3d-grid {
  display: flex;
  flex-direction: column;
}

.b3d-row {
  display: grid;
}

.b3d-row-top {
  grid-template-columns: minmax(0, 2fr) minmax(0, 1fr) minmax(0, 1fr);
}

.b3d-row-bottom {
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr) minmax(0, 2fr);
  border-top: 1px solid var(--p-line);
}

.b3d-card {
  display: flex;
  flex-direction: column;
  padding: 18px 18px 24px;
  min-width: 0;
}

.b3d-row > .b3d-card:first-child {
  padding-left: 0;
}

.b3d-row > .b3d-card:last-child {
  padding-right: 0;
}

.b3d-row > .b3d-card + .b3d-card {
  border-left: 1px solid var(--p-line);
}

/* RECESSED 3D STAGE */
.b3d-stage {
  position: relative;
  height: 236px;
  border-radius: 10px;
  overflow: hidden;
  background: var(--b3d-stage-bg);
  border: 1px solid var(--b3d-stage-border);
  box-shadow: var(--b3d-stage-shadow);
  user-select: none;
  isolation: isolate;
}

/* Seamless 4-edge radial & directional vignette melt */
.b3d-vignette {
  position: absolute;
  inset: 0;
  z-index: 6;
  pointer-events: none;
  background:
    linear-gradient(180deg, var(--b3d-stage-bg) 0%, transparent 18%, transparent 74%, var(--b3d-stage-bg) 100%),
    linear-gradient(90deg, var(--b3d-stage-bg) 0%, transparent 14%, transparent 82%, var(--b3d-stage-bg) 100%),
    radial-gradient(ellipse 84% 78% at 50% 48%, transparent 52%, var(--b3d-stage-bg) 100%);
}

/* SHARED 3D SCENE & FLOAT MOTION */
.b3d-scene {
  position: absolute;
  inset: -14px;
  display: flex;
  align-items: center;
  justify-content: center;
  transform-style: preserve-3d;
  will-change: transform;
  transition: transform 0.55s var(--b3d-ease);
}

.b3d-float {
  background: var(--b3d-panel-elevated);
  border: 1px solid var(--b3d-panel-border);
  box-shadow: var(--b3d-rim), var(--b3d-float-shadow);
  transition: transform 0.55s var(--b3d-ease), border-color 0.4s ease;
}

/* ============================================================================
   CARD 1: KNOWLEDGE WORKBENCH (2fr)
   ============================================================================ */
.b3d-scene-workbench {
  transform: perspective(1100px) rotateX(20deg) rotateY(15deg) rotateZ(-11deg) scale(1.04) translate(-4px, 4px);
}

@media (hover: hover) {
  .b3d-card[data-card='workbench']:hover .b3d-scene-workbench {
    transform: perspective(1100px) rotateX(16deg) rotateY(12deg) rotateZ(-9deg) scale(1.07) translate(-2px, 0px);
  }
}

.wb-shell {
  display: grid;
  grid-template-columns: 265px 220px;
  gap: 14px;
  width: 500px;
  color: var(--b3d-ink);
  font-size: 11px;
}

.wb-pane-left {
  background: var(--b3d-panel-bg);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 10px;
  padding: 12px;
  box-shadow: var(--b3d-rim), 0 18px 36px rgba(0, 0, 0, 0.55);
}

.wb-topbar {
  display: flex;
  align-items: center;
  gap: 7px;
  padding-bottom: 10px;
  margin-bottom: 8px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.06);
}

.wb-dot-logo {
  width: 8px;
  height: 8px;
  border-radius: 3px;
  background: linear-gradient(135deg, #e4e6ec, #6b707e);
}

.wb-title {
  font-weight: 600;
  font-size: 11.5px;
  letter-spacing: -0.01em;
}

.wb-tools {
  margin-left: auto;
  font-family: var(--p-mono);
  font-size: 9.5px;
  color: var(--b3d-ink-faint);
}

.wb-tree {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.wb-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 8px;
  border-radius: 7px;
  white-space: nowrap;
}

.wb-item-dim {
  opacity: 0.52;
  color: var(--b3d-ink-dim);
}

.wb-node-dot {
  width: 6px;
  height: 6px;
  border-radius: 999px;
  flex: none;
}

.wb-dot-blue { background: var(--b3d-accent-blue); }
.wb-dot-muted { background: #5a6070; }
.wb-dot-warn { background: var(--b3d-accent-warn); }

.wb-tag {
  margin-left: auto;
  font-family: var(--p-mono);
  font-size: 9.5px;
  color: var(--b3d-ink-faint);
}

.wb-item-focus {
  position: relative;
  background: linear-gradient(90deg, rgba(99, 102, 241, 0.22), rgba(99, 102, 241, 0.06));
  border: 1px solid rgba(129, 140, 248, 0.45);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.16), 0 0 22px rgba(99, 102, 241, 0.28);
  color: #f8fafc;
  font-weight: 560;
}

.wb-focus-badge {
  display: inline-grid;
  place-items: center;
  width: 16px;
  height: 16px;
  border-radius: 4px;
  background: rgba(99, 102, 241, 0.35);
  color: #c7d2fe;
  font-family: var(--p-mono);
  font-size: 10px;
}

.wb-focus-text {
  overflow: hidden;
  text-overflow: ellipsis;
}

.wb-focus-status {
  margin-left: auto;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-family: var(--p-mono);
  font-size: 9.5px;
  color: var(--b3d-accent-emerald);
}

.wb-live-dot {
  width: 5px;
  height: 5px;
  border-radius: 999px;
  background: var(--b3d-accent-emerald);
  box-shadow: 0 0 8px var(--b3d-accent-emerald);
}

.wb-pane-right {
  padding: 18px 10px 10px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  opacity: 0.54;
}

.wb-feed-meta {
  font-family: var(--p-mono);
  font-size: 9.5px;
  color: var(--b3d-ink-faint);
}

.wb-feed-strong {
  color: var(--b3d-ink);
  font-weight: 500;
}

.wb-feed-line {
  font-size: 10.5px;
  line-height: 1.45;
  color: var(--b3d-ink-dim);
}

.wb-feed-code {
  padding: 5px 7px;
  border-radius: 5px;
  background: rgba(255, 255, 255, 0.04);
  border: 1px solid rgba(255, 255, 255, 0.07);
  font-family: var(--p-mono);
  font-size: 9.5px;
  color: var(--b3d-accent-blue);
}

/* ============================================================================
   CARD 2: MCP & OFFICIAL SKILL (1fr)
   ============================================================================ */
.b3d-scene-mcp {
  transform: perspective(1000px) rotateX(22deg) rotateY(14deg) rotateZ(-12deg) scale(1.02);
}

@media (hover: hover) {
  .b3d-card[data-card='mcp']:hover .b3d-scene-mcp {
    transform: perspective(1000px) rotateX(18deg) rotateY(10deg) rotateZ(-9deg) scale(1.06);
  }
  .b3d-card[data-card='mcp']:hover .mcp-popover {
    transform: translate3d(20px, -2px, 28px);
  }
}

.mcp-bg-panel {
  width: 210px;
  padding: 12px;
  border-radius: 9px;
  background: var(--b3d-panel-bg);
  border: 1px solid rgba(255, 255, 255, 0.07);
  opacity: 0.45;
  transform: translate(-34px, 6px);
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: 10.5px;
  color: var(--b3d-ink-dim);
}

.mcp-bg-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.mcp-bg-chip {
  padding: 2px 6px;
  border-radius: 4px;
  background: rgba(255, 255, 255, 0.06);
  color: var(--b3d-ink);
  font-family: var(--p-mono);
  font-size: 9.5px;
}

.mcp-bg-muted {
  color: var(--b3d-ink-faint);
}

.mcp-popover {
  position: absolute;
  width: 178px;
  padding: 8px;
  border-radius: 10px;
  transform: translate3d(20px, 2px, 20px);
  color: var(--b3d-ink);
  font-size: 11px;
}

.mcp-pop-group {
  padding: 2px 6px 4px;
  font-size: 9.5px;
  color: var(--b3d-ink-faint);
  letter-spacing: 0.04em;
}

.mcp-pop-item {
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 5px 7px;
  border-radius: 6px;
  color: var(--b3d-ink-dim);
}

.mcp-pop-active {
  background: linear-gradient(90deg, rgba(99, 102, 241, 0.24), rgba(255, 255, 255, 0.06));
  border: 1px solid rgba(129, 140, 248, 0.35);
  color: #ffffff;
  font-weight: 560;
}

.mcp-play {
  font-size: 9.5px;
  color: var(--b3d-accent-blue);
}

.mcp-check {
  margin-left: auto;
  color: var(--b3d-accent-emerald);
  font-weight: 700;
}

.mcp-bullet {
  width: 5px;
  height: 5px;
  border-radius: 999px;
  background: #5c6270;
}

.mcp-pop-divider {
  height: 1px;
  margin: 5px 4px;
  background: rgba(255, 255, 255, 0.08);
}

.mcp-pop-foot {
  margin-top: 6px;
  padding: 5px 7px 2px;
  border-top: 1px solid rgba(255, 255, 255, 0.07);
  display: flex;
  align-items: center;
  gap: 6px;
  font-family: var(--p-mono);
  font-size: 9.5px;
  color: var(--b3d-accent-blue);
}

.mcp-foot-dot {
  width: 5px;
  height: 5px;
  border-radius: 999px;
  background: var(--b3d-accent-indigo);
  box-shadow: 0 0 8px var(--b3d-accent-indigo);
}

/* ============================================================================
   CARD 3: FEYNMAN REVIEW (1fr)
   ============================================================================ */
.b3d-scene-feynman {
  transform: perspective(1000px) rotateX(22deg) rotateY(14deg) rotateZ(-12deg) scale(1.03);
}

@media (hover: hover) {
  .b3d-card[data-card='feynman']:hover .b3d-scene-feynman {
    transform: perspective(1000px) rotateX(18deg) rotateY(10deg) rotateZ(-9deg) scale(1.06);
  }
  .b3d-card[data-card='feynman']:hover .feyn-code-card {
    transform: translate3d(14px, -4px, 28px);
  }
}

.feyn-bg-doc {
  width: 240px;
  opacity: 0.42;
  color: var(--b3d-ink-dim);
  font-size: 10px;
  line-height: 1.55;
  display: flex;
  flex-direction: column;
  gap: 8px;
  transform: translate(-18px, -6px);
}

.feyn-bg-doc p {
  margin: 0;
}

.feyn-code-card {
  position: absolute;
  width: 222px;
  border-radius: 10px;
  overflow: hidden;
  transform: translate3d(14px, 2px, 20px);
}

.feyn-code-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  padding: 7px 9px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
  background: rgba(255, 255, 255, 0.03);
}

.feyn-file {
  font-family: var(--p-mono);
  font-size: 9.5px;
  color: var(--b3d-ink);
  font-weight: 560;
}

.feyn-badge {
  padding: 2px 6px;
  border-radius: 999px;
  background: rgba(52, 211, 153, 0.14);
  border: 1px solid rgba(52, 211, 153, 0.36);
  color: var(--b3d-accent-emerald);
  font-family: var(--p-mono);
  font-size: 9px;
  font-weight: 600;
  box-shadow: 0 0 12px rgba(52, 211, 153, 0.22);
  white-space: nowrap;
}

.feyn-code-body {
  padding: 7px 0;
  font-family: var(--p-mono);
  font-size: 9.5px;
  line-height: 1.65;
  color: var(--b3d-ink-dim);
}

.feyn-line {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 1px 9px;
  white-space: nowrap;
}

.feyn-ln {
  width: 14px;
  text-align: right;
  color: var(--b3d-ink-faint);
  flex: none;
}

.feyn-line-del {
  background: rgba(248, 113, 113, 0.12);
  color: #fca5a5;
}

.feyn-line-add {
  background: rgba(52, 211, 153, 0.14);
  box-shadow: inset 2px 0 0 var(--b3d-accent-emerald);
  color: #a7f3d0;
}

/* ============================================================================
   CARD 4: QUICK CAPTURE & ⌘K (1fr)
   ============================================================================ */
.b3d-scene-capture {
  transform: perspective(1000px) rotateX(22deg) rotateY(15deg) rotateZ(-13deg) scale(1.02);
}

@media (hover: hover) {
  .b3d-card[data-card='capture']:hover .b3d-scene-capture {
    transform: perspective(1000px) rotateX(18deg) rotateY(11deg) rotateZ(-10deg) scale(1.06);
  }
  .b3d-card[data-card='capture']:hover .cap-quote-card {
    transform: translate3d(26px, -6px, 28px);
  }
}

.cap-inbox {
  width: 160px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  opacity: 0.48;
  transform: translate(-52px, 16px);
  font-family: var(--p-mono);
  font-size: 10px;
  color: var(--b3d-ink-dim);
}

.cap-row {
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 5px 8px;
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.03);
  border: 1px solid rgba(255, 255, 255, 0.05);
}

.cap-dot {
  width: 6px;
  height: 6px;
  border-radius: 999px;
}

.cap-dot-ok { background: var(--b3d-accent-emerald); }
.cap-dot-warn { background: var(--b3d-accent-warn); }
.cap-dot-info { background: var(--b3d-accent-blue); }
.cap-dot-muted { background: #5a6070; }

.cap-id {
  color: var(--b3d-ink);
}

.cap-age {
  margin-left: auto;
  color: var(--b3d-ink-faint);
  font-size: 9px;
}

.cap-quote-card {
  position: absolute;
  width: 196px;
  padding: 11px 12px;
  border-radius: 10px;
  transform: translate3d(26px, -2px, 20px);
}

.cap-quote-text {
  margin: 0;
  font-size: 10.5px;
  line-height: 1.55;
  color: var(--b3d-ink);
}

.cap-quote-foot {
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  display: flex;
  align-items: center;
}

.cap-kbd-pill {
  padding: 2px 7px;
  border-radius: 5px;
  background: rgba(96, 165, 250, 0.14);
  border: 1px solid rgba(96, 165, 250, 0.34);
  font-family: var(--p-mono);
  font-size: 9px;
  color: #bfdbfe;
  white-space: nowrap;
}

/* ============================================================================
   CARD 5: CYCLES & DIGEST (1fr)
   ============================================================================ */
.b3d-scene-cycles {
  transform: perspective(1000px) rotateX(22deg) rotateY(15deg) rotateZ(-13deg) scale(1.02);
}

@media (hover: hover) {
  .b3d-card[data-card='cycles']:hover .b3d-scene-cycles {
    transform: perspective(1000px) rotateX(18deg) rotateY(11deg) rotateZ(-10deg) scale(1.06);
  }
  .b3d-card[data-card='cycles']:hover .cyc-popover {
    transform: translate3d(4px, 10px, 28px);
  }
}

.cyc-bg-bar {
  position: absolute;
  top: 28px;
  display: flex;
  gap: 8px;
  opacity: 0.45;
  transform: translate(-12px, 0);
}

.cyc-bg-pill {
  padding: 4px 8px;
  border-radius: 6px;
  background: var(--b3d-panel-bg);
  border: 1px solid rgba(255, 255, 255, 0.08);
  font-family: var(--p-mono);
  font-size: 9.5px;
  color: var(--b3d-ink-dim);
}

.cyc-popover {
  width: 214px;
  padding: 10px 11px;
  border-radius: 10px;
  transform: translate3d(4px, 14px, 20px);
}

.cyc-pop-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 8px;
  margin-bottom: 7px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}

.cyc-pop-title {
  font-size: 11px;
  font-weight: 600;
  color: var(--b3d-ink);
}

.cyc-switch {
  position: relative;
  width: 24px;
  height: 13px;
  border-radius: 999px;
  background: var(--b3d-accent-indigo);
  box-shadow: 0 0 12px rgba(99, 102, 241, 0.55);
}

.cyc-switch::after {
  content: '';
  position: absolute;
  top: 2px;
  right: 2px;
  width: 9px;
  height: 9px;
  border-radius: 999px;
  background: #ffffff;
}

.cyc-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.cyc-item {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 10.5px;
  color: var(--b3d-ink-faint);
}

.cyc-item.is-checked {
  color: var(--b3d-ink);
}

.cyc-box {
  display: inline-grid;
  place-items: center;
  width: 14px;
  height: 14px;
  border-radius: 4px;
  border: 1px solid rgba(255, 255, 255, 0.16);
  background: rgba(255, 255, 255, 0.03);
  font-size: 9px;
  font-weight: 700;
  color: #ffffff;
  flex: none;
}

.cyc-item.is-checked .cyc-box {
  border-color: rgba(129, 140, 248, 0.8);
  background: linear-gradient(135deg, #6366f1, #4f46e5);
  box-shadow: 0 0 10px rgba(99, 102, 241, 0.5);
}

.cyc-label {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ============================================================================
   CARD 6: TEAMS & MARKDOWN VAULT (2fr)
   ============================================================================ */
.b3d-scene-teams {
  transform: perspective(1100px) rotateX(22deg) rotateY(12deg) rotateZ(-11deg) scale(1.04) translate(4px, 4px);
}

@media (hover: hover) {
  .b3d-card[data-card='teams']:hover .b3d-scene-teams {
    transform: perspective(1100px) rotateX(18deg) rotateY(9deg) rotateZ(-9deg) scale(1.07) translate(2px, 0px);
  }
  .b3d-card[data-card='teams']:hover .team-yaml {
    transform: translate3d(0, -3px, 24px);
  }
}

.team-doc {
  width: 468px;
  display: flex;
  flex-direction: column;
  gap: 11px;
  color: var(--b3d-ink);
}

.team-intro {
  margin: 0;
  font-size: 10.5px;
  color: var(--b3d-ink-dim);
  opacity: 0.48;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.team-table {
  border-radius: 9px;
  border: 1px solid rgba(255, 255, 255, 0.09);
  background: var(--b3d-panel-bg);
  overflow: visible;
  font-size: 10.5px;
}

.team-tr {
  display: grid;
  grid-template-columns: minmax(0, 1.8fr) minmax(0, 1fr) minmax(0, 0.8fr);
  align-items: center;
  gap: 10px;
  padding: 7px 11px;
  border-top: 1px solid rgba(255, 255, 255, 0.06);
  color: var(--b3d-ink-dim);
}

.team-thead {
  border-top: 0;
  font-size: 9.5px;
  color: var(--b3d-ink-faint);
  font-weight: 560;
}

.team-row-active {
  background: rgba(56, 189, 248, 0.08);
  color: #f8fafc;
}

.team-cell-selected {
  position: relative;
  display: inline-flex;
  align-items: center;
  padding: 2px 6px;
  margin-left: -6px;
  border-radius: 4px;
  background: rgba(56, 189, 248, 0.16);
  box-shadow: inset 2px 0 0 var(--b3d-accent-cyan);
  font-weight: 560;
  width: fit-content;
}

.team-cursor-pill {
  position: absolute;
  top: -17px;
  left: 52px;
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--b3d-accent-cyan);
  color: #06131c;
  font-family: var(--p-mono);
  font-size: 8.5px;
  font-weight: 700;
  box-shadow: 0 4px 12px rgba(56, 189, 248, 0.45);
  white-space: nowrap;
}

.team-status-chip {
  font-style: normal;
  padding: 2px 7px;
  border-radius: 5px;
  background: rgba(255, 255, 255, 0.06);
  font-family: var(--p-mono);
  font-size: 9.5px;
  color: var(--b3d-ink-dim);
}

.team-status-ok {
  background: rgba(52, 211, 153, 0.14);
  color: var(--b3d-accent-emerald);
}

.team-role {
  font-family: var(--p-mono);
  font-size: 9.5px;
  color: var(--b3d-ink-faint);
}

.team-yaml {
  padding: 8px 11px;
  border-radius: 9px;
  font-family: var(--p-mono);
  font-size: 10px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  transform: translate3d(0, 0, 16px);
}

.team-yaml-highlight {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  width: fit-content;
  padding: 2px 7px;
  border-radius: 5px;
  background: rgba(99, 102, 241, 0.24);
  border: 1px solid rgba(129, 140, 248, 0.4);
  color: #e0e7ff;
  box-shadow: 0 0 18px rgba(99, 102, 241, 0.28);
}

.team-yaml-caret {
  width: 2px;
  height: 11px;
  border-radius: 1px;
  background: #a5b4fc;
}

.team-yaml-sub {
  color: var(--b3d-ink-faint);
  font-size: 9.5px;
}

/* ============================================================================
   MINIMAL EDITORIAL CARD FOOTER
   ============================================================================ */
.b3d-footer {
  display: flex;
  flex-direction: column;
  padding-top: 16px;
}

.b3d-card-title {
  margin: 0;
  font-size: 15.5px;
  font-weight: 600;
  letter-spacing: -0.015em;
  color: var(--p-text);
}

.b3d-card-sub {
  margin: 5px 0 0;
  font-size: 13px;
  line-height: 1.5;
  color: var(--p-muted);
}

.b3d-actions {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-top: 14px;
}

.b3d-pill-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 30px;
  padding: 0 12px;
  border-radius: 999px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-surface);
  color: var(--p-text);
  font-size: 12px;
  font-weight: 550;
  text-decoration: none;
  box-shadow: var(--p-inset);
  transition: background-color 0.2s ease, border-color 0.2s ease, transform 0.2s ease;
}

@media (hover: hover) {
  .b3d-pill-btn:hover {
    background: var(--p-surface-elevated);
    border-color: var(--p-faint);
  }
}

.b3d-pill-btn:active {
  transform: scale(0.97);
}

.b3d-link-muted {
  font-size: 12.5px;
  color: var(--p-muted);
  text-decoration: none;
  transition: color 0.2s ease;
}

.b3d-link-muted:hover {
  color: var(--p-text);
}

/* ============================================================================
   RESPONSIVE STACKING (< 960px & < 640px)
   ============================================================================ */
@media (max-width: 960px) {
  .b3d-row-top,
  .b3d-row-bottom {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .b3d-card-wide {
    grid-column: span 2;
  }

  .b3d-row > .b3d-card {
    padding: 18px 14px 22px;
    border-left: 0;
  }

  .b3d-row-top > .b3d-card:first-child {
    padding-inline: 0;
    border-bottom: 1px solid var(--p-line);
  }

  .b3d-row-top > .b3d-card:nth-child(2) {
    padding-left: 0;
  }

  .b3d-row-top > .b3d-card:nth-child(3) {
    padding-right: 0;
    border-left: 1px solid var(--p-line);
  }

  .b3d-row-bottom > .b3d-card:nth-child(1) {
    padding-left: 0;
    border-bottom: 1px solid var(--p-line);
  }

  .b3d-row-bottom > .b3d-card:nth-child(2) {
    padding-right: 0;
    border-left: 1px solid var(--p-line);
    border-bottom: 1px solid var(--p-line);
  }

  .b3d-row-bottom > .b3d-card:nth-child(3) {
    padding-inline: 0;
  }
}

@media (max-width: 640px) {
  .b3d-row-top,
  .b3d-row-bottom {
    grid-template-columns: minmax(0, 1fr);
  }

  .b3d-card-wide {
    grid-column: span 1;
  }

  .b3d-row > .b3d-card,
  .b3d-row-top > .b3d-card:nth-child(n),
  .b3d-row-bottom > .b3d-card:nth-child(n) {
    padding: 18px 0 22px;
    border-left: 0;
    border-bottom: 1px solid var(--p-line);
  }

  .b3d-row-bottom > .b3d-card:last-child {
    border-bottom: 0;
  }

  .b3d-stage {
    height: 212px;
  }
}

/* MOTION BUDGET & REDUCED MOTION */
:global(.portal-shell.is-motion-idle) .b3d-scene,
:global(.portal-shell.is-motion-idle) .b3d-float {
  transition: none !important;
}

@media (prefers-reduced-motion: reduce) {
  .b3d-scene,
  .b3d-float,
  .b3d-pill-btn,
  .b3d-link-muted {
    transition: none !important;
  }
}
</style>
