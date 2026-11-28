<script setup lang="ts">
import { computed, ref } from 'vue'
import { Gauge, Layers, Timer } from 'lucide-vue-next'
import StatusBadge from '@/components/StatusBadge.vue'
import KnowledgeGraphCanvas, {
  type GraphRenderMetrics,
} from '@/modules/graph/KnowledgeGraphCanvas.vue'
import {
  generateMockGraph,
  summarizeGraphModel,
  type BenchmarkScale,
} from '@/modules/graph/mockGenerator'
import { GRAPH_STATUS_ORDER } from '@/modules/graph/semantics'
import { useWorkbenchStore } from '@/stores/workbench'

const store = useWorkbenchStore()

const scales: BenchmarkScale[] = [100, 500, 2000]
const activeScale = ref<BenchmarkScale>(100)
const selectedNodeId = ref<string | null>(null)
const focusedNodeId = ref<string | null>(null)

const metrics = ref<GraphRenderMetrics>({
  firstRenderMs: 0,
  nodeCount: 0,
  edgeCount: 0,
  fps: 60,
})

const mockModel = computed(() => generateMockGraph(activeScale.value))
const summary = computed(() => summarizeGraphModel(mockModel.value))

function selectScale(scale: BenchmarkScale) {
  activeScale.value = scale
  selectedNodeId.value = null
  focusedNodeId.value = null
}
</script>

<template>
  <div class="flex h-full flex-col overflow-hidden">
    <!-- HAN-203 Telemetry & Scale Switch Bar -->
    <div
      class="flex flex-wrap items-center justify-between gap-3 border-b border-[var(--border-subtle)] bg-[var(--bg-surface)] px-4 py-2.5 text-xs"
    >
      <div class="flex items-center gap-3">
        <span class="font-semibold text-[var(--text-primary)]">节点规模切换</span>
        <div
          class="inline-flex rounded-md border border-[var(--border-subtle)] bg-[var(--bg-app)] p-0.5"
          role="group"
          aria-label="压测节点规模"
        >
          <button
            v-for="scale in scales"
            :key="scale"
            type="button"
            class="tabular-nums rounded px-2.5 py-1 font-mono text-xs font-medium transition-colors"
            :class="
              activeScale === scale
                ? 'bg-[var(--accent)] text-white'
                : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'
            "
            @click="selectScale(scale)"
          >
            {{ scale }} 节点
          </button>
        </div>
      </div>

      <!-- Real-time Metrics -->
      <div class="flex flex-wrap items-center gap-4 tabular-nums">
        <div class="flex items-center gap-1.5 text-[var(--text-secondary)]">
          <Layers class="h-3.5 w-3.5 text-[var(--text-muted)]" />
          <span>节点</span>
          <strong class="font-mono text-[var(--text-primary)]" data-testid="bench-node-count">
            {{ metrics.nodeCount }}
          </strong>
          <span class="text-[var(--text-muted)]">({{ summary.totalKnowledgeNodes }} + 1 根)</span>
        </div>

        <div class="flex items-center gap-1.5 text-[var(--text-secondary)]">
          <Timer class="h-3.5 w-3.5 text-[var(--text-muted)]" />
          <span>首次渲染</span>
          <strong class="font-mono text-[var(--accent)]" data-testid="bench-render-ms">
            {{ metrics.firstRenderMs.toFixed(1) }} ms
          </strong>
        </div>

        <div class="flex items-center gap-1.5 text-[var(--text-secondary)]">
          <Gauge class="h-3.5 w-3.5 text-[var(--text-muted)]" />
          <span>实时帧率</span>
          <strong class="font-mono text-[var(--status-green)]" data-testid="bench-fps">
            {{ metrics.fps }} FPS
          </strong>
        </div>
      </div>
    </div>

    <!-- Status Distribution Bar -->
    <div
      class="flex flex-wrap items-center justify-between gap-2 border-b border-[var(--border-subtle)] bg-[var(--bg-sidebar)] px-4 py-1.5 text-[11px]"
    >
      <div class="flex flex-wrap items-center gap-1.5">
        <span class="text-[var(--text-muted)]">五态分布：</span>
        <StatusBadge
          v-for="key in GRAPH_STATUS_ORDER"
          :key="key"
          :color-key="key"
          :count="summary.statusDistribution[key]"
          compact
        />
      </div>
      <span class="tabular-nums font-mono text-[var(--text-muted)]">
        边数 {{ summary.totalEdges }} · 最大深度 L{{ summary.maxDepth }} · 确定性种子 20260301
      </span>
    </div>

    <!-- Interactive G6 Canvas -->
    <div class="min-h-0 flex-1">
      <KnowledgeGraphCanvas
        :model="mockModel"
        :selected-node-id="selectedNodeId"
        :focused-node-id="focusedNodeId"
        :theme="store.resolvedTheme"
        @select-node="selectedNodeId = $event"
        @focus-node="focusedNodeId = $event"
        @render-metrics="metrics = $event"
      />
    </div>
  </div>
</template>
