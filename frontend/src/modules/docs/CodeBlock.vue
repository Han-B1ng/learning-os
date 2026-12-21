<script setup lang="ts">
import { ref } from 'vue'
import { Check, Copy } from 'lucide-vue-next'

const props = withDefaults(
  defineProps<{
    code: string
    language?: string
    title?: string
  }>(),
  {
    language: 'bash',
    title: '',
  },
)

const copied = ref(false)

async function copy() {
  try {
    await navigator.clipboard.writeText(props.code)
    copied.value = true
    window.setTimeout(() => {
      copied.value = false
    }, 1800)
  } catch {
    // Ignore clipboard unavailability in non-secure test contexts.
  }
}
</script>

<template>
  <div class="doc-code">
    <div class="doc-code-bar">
      <span class="doc-code-meta">{{ props.title || props.language }}</span>
      <button type="button" class="doc-copy-btn" @click="copy">
        <Check v-if="copied" class="size-3.5" />
        <Copy v-else class="size-3.5" />
        {{ copied ? '已复制' : '复制' }}
      </button>
    </div>
    <pre class="doc-code-pre"><code>{{ props.code }}</code></pre>
  </div>
</template>

<style scoped>
.doc-code {
  border: 1px solid var(--p-line, var(--border-subtle));
  border-radius: 10px;
  background: var(--p-surface, var(--bg-surface));
  overflow: hidden;
}

.doc-code-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  padding: 0.48rem 0.8rem;
  border-bottom: 1px solid var(--p-line, var(--border-subtle));
  background: var(--p-glass, var(--bg-surface-subtle));
}

.doc-code-meta {
  font-family: var(--p-mono, ui-monospace, SFMono-Regular, Menlo, monospace);
  font-size: 0.72rem;
  color: var(--p-muted, var(--text-muted));
}

.doc-copy-btn {
  display: inline-flex;
  align-items: center;
  gap: 0.3rem;
  padding: 0.2rem 0.55rem;
  border-radius: 6px;
  border: 1px solid var(--p-line-strong, var(--border-subtle));
  background: var(--p-surface-elevated, var(--bg-surface));
  color: var(--p-muted, var(--text-secondary));
  font-size: 0.72rem;
  cursor: pointer;
  transition: border-color 0.16s, color 0.16s;
}

.doc-copy-btn:hover {
  border-color: var(--p-text, var(--border-strong));
  color: var(--p-text, var(--text-primary));
}

.doc-code-pre {
  margin: 0;
  padding: 0.85rem 1rem;
  overflow-x: auto;
  scrollbar-width: thin;
  scrollbar-color: var(--p-line-strong, var(--border-strong)) transparent;
  font-family: var(--p-mono, ui-monospace, SFMono-Regular, Menlo, monospace);
  font-size: 0.78rem;
  line-height: 1.62;
  color: var(--p-text, var(--text-primary));
}
</style>
