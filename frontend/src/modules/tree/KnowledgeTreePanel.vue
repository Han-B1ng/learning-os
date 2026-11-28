<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { AlertCircle, FolderPlus, Loader2, Plus } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import {
  useCreateNodeMutation,
  useKnowledgeTreeQuery,
  useMoveNodeMutation,
  useUpdateNodeMutation,
} from '@/api/queries'
import type { KnowledgeTreeNodeResponse, UUID } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import { useWorkbenchStore } from '@/stores/workbench'
import KnowledgeTreeItem from './KnowledgeTreeItem.vue'
import { collectDescendantIds, flattenKnowledgeTree } from './treeUtils'

const props = defineProps<{
  workspaceId: UUID
}>()

const router = useRouter()
const store = useWorkbenchStore()

const treeQuery = useKnowledgeTreeQuery(() => props.workspaceId)
const createMutation = useCreateNodeMutation()
const updateMutation = useUpdateNodeMutation()
const moveMutation = useMoveNodeMutation()

const treeNodes = computed(() => treeQuery.data.value ?? [])
const flatOptions = computed(() => flattenKnowledgeTree(treeNodes.value))

// Create modal state
const createOpen = ref(false)
const createParent = ref<KnowledgeTreeNodeResponse | null>(null)
const createName = ref('')
const createError = ref('')

// Rename modal state
const renameOpen = ref(false)
const renameTarget = ref<KnowledgeTreeNodeResponse | null>(null)
const renameName = ref('')
const renameError = ref('')

// Move modal state
const moveOpen = ref(false)
const moveTarget = ref<KnowledgeTreeNodeResponse | null>(null)
const moveParentId = ref<string>('__ROOT__')
const moveError = ref('')

const moveDescendantIds = computed(() => {
  if (!moveTarget.value) return new Set<UUID>()
  return collectDescendantIds(moveTarget.value)
})

function handleSelectNode(node: KnowledgeTreeNodeResponse) {
  store.selectNode(node.id)
  if (router.currentRoute.value.name !== 'graph') {
    void router.push({ name: 'graph' })
  }
}

function openCreateModal(parent: KnowledgeTreeNodeResponse | null) {
  createParent.value = parent
  createName.value = ''
  createError.value = ''
  createOpen.value = true
}

function openRenameModal(node: KnowledgeTreeNodeResponse) {
  renameTarget.value = node
  renameName.value = node.name
  renameError.value = ''
  renameOpen.value = true
}

function openMoveModal(node: KnowledgeTreeNodeResponse) {
  moveTarget.value = node
  moveParentId.value = node.parentId ?? '__ROOT__'
  moveError.value = ''
  moveOpen.value = true
}

async function submitCreate() {
  const name = createName.value.trim()
  if (!name) {
    createError.value = '请输入知识板块名称'
    return
  }
  createError.value = ''
  try {
    const created = await createMutation.mutateAsync({
      workspaceId: props.workspaceId,
      payload: {
        name,
        parentId: createParent.value?.id ?? null,
      },
    })
    if (createParent.value) {
      store.setNodeExpanded(createParent.value.id, true)
    }
    store.selectNode(created.id)
    store.pushToast(`已创建板块「${created.name}」`, 'success')
    createOpen.value = false
  } catch (err) {
    createError.value = normalizeApiError(err).message
  }
}

async function submitRename() {
  const target = renameTarget.value
  const name = renameName.value.trim()
  if (!target) return
  if (!name) {
    renameError.value = '名称不能为空'
    return
  }
  renameError.value = ''
  try {
    await updateMutation.mutateAsync({
      workspaceId: props.workspaceId,
      nodeId: target.id,
      payload: {
        name,
        version: target.version,
      },
    })
    store.pushToast(`已重命名为「${name}」`, 'success')
    renameOpen.value = false
  } catch (err) {
    renameError.value = normalizeApiError(err).message
  }
}

async function submitMove() {
  const target = moveTarget.value
  if (!target) return
  moveError.value = ''
  const nextParentId = moveParentId.value === '__ROOT__' ? null : moveParentId.value

  try {
    await moveMutation.mutateAsync({
      workspaceId: props.workspaceId,
      nodeId: target.id,
      payload: {
        parentId: nextParentId,
        version: target.version,
      },
    })
    if (nextParentId) {
      store.setNodeExpanded(nextParentId, true)
    }
    store.pushToast(`已移动板块「${target.name}」`, 'success')
    moveOpen.value = false
  } catch (err) {
    const normalized = normalizeApiError(err)
    moveError.value = normalized.message
    if (normalized.isConflict) {
      store.pushToast(normalized.message, 'error', 6000)
    }
  }
}
</script>

<template>
  <div class="flex min-h-0 flex-1 flex-col">
    <div class="flex items-center justify-between px-3 py-1.5">
      <span class="text-[11px] font-semibold tracking-wider text-[var(--text-muted)] uppercase">
        Knowledge Tree
      </span>
      <button
        type="button"
        class="flex h-5 w-5 items-center justify-center rounded text-[var(--text-muted)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]"
        title="新建顶层知识板块"
        aria-label="新建顶层知识板块"
        @click="openCreateModal(null)"
      >
        <Plus class="h-3.5 w-3.5" />
      </button>
    </div>

    <div class="flex-1 overflow-y-auto px-1.5 pb-3" role="tree" aria-label="知识树">
      <div
        v-if="treeQuery.isLoading.value"
        class="flex items-center gap-2 px-3 py-4 text-xs text-[var(--text-muted)]"
      >
        <Loader2 class="h-3.5 w-3.5 animate-spin" />
        <span>加载知识树…</span>
      </div>

      <div
        v-else-if="treeQuery.isError.value"
        class="mx-2 rounded-md border border-red-500/30 bg-red-500/10 p-2.5 text-xs text-red-600 dark:text-red-400"
      >
        <div class="flex items-center gap-1.5 font-medium">
          <AlertCircle class="h-3.5 w-3.5 shrink-0" />
          <span>知识树加载失败</span>
        </div>
        <p class="mt-1 text-[11px] opacity-90">
          {{ normalizeApiError(treeQuery.error.value).message }}
        </p>
        <button
          type="button"
          class="mt-2 rounded border border-current/30 px-2 py-0.5 text-[11px] hover:bg-current/10"
          @click="treeQuery.refetch()"
        >
          重试
        </button>
      </div>

      <div
        v-else-if="treeNodes.length === 0"
        class="mx-2 rounded-lg border border-dashed border-[var(--border-strong)] p-3 text-center"
      >
        <FolderPlus class="mx-auto h-5 w-5 text-[var(--text-muted)]" />
        <p class="mt-1.5 text-xs text-[var(--text-secondary)]">暂无知识板块</p>
        <button
          type="button"
          class="mt-2 inline-flex items-center gap-1 rounded-md bg-[var(--accent)] px-2.5 py-1 text-xs font-medium text-white hover:opacity-90"
          @click="openCreateModal(null)"
        >
          <Plus class="h-3 w-3" />
          <span>新建首个板块</span>
        </button>
      </div>

      <template v-else>
        <KnowledgeTreeItem
          v-for="node in treeNodes"
          :key="node.id"
          :node="node"
          :depth="0"
          @select="handleSelectNode"
          @create-child="openCreateModal"
          @rename="openRenameModal"
          @move="openMoveModal"
        />
      </template>
    </div>

    <!-- Create Node Modal -->
    <BaseModal
      :open="createOpen"
      :title="createParent ? `在「${createParent.name}」下新建子板块` : '新建顶层知识板块'"
      @close="createOpen = false"
    >
      <form class="space-y-3" @submit.prevent="submitCreate">
        <div>
          <label class="block text-xs font-medium text-[var(--text-secondary)]" for="node-create-name">
            板块名称
          </label>
          <input
            id="node-create-name"
            v-model="createName"
            type="text"
            maxlength="200"
            autofocus
            placeholder="例如：Operating Systems / 分布式共识"
            class="mt-1.5 w-full rounded-md border border-[var(--border-strong)] bg-[var(--bg-app)] px-3 py-1.5 text-sm text-[var(--text-primary)] placeholder:text-[var(--text-muted)]"
          />
        </div>

        <p v-if="createError" class="text-xs text-red-600 dark:text-red-400">
          {{ createError }}
        </p>

        <div class="flex justify-end gap-2 pt-1">
          <button
            type="button"
            class="rounded-md border border-[var(--border-strong)] px-3 py-1.5 text-xs font-medium text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)]"
            @click="createOpen = false"
          >
            取消
          </button>
          <button
            type="submit"
            :disabled="createMutation.isPending.value"
            class="rounded-md bg-[var(--accent)] px-3 py-1.5 text-xs font-medium text-white hover:opacity-90 disabled:opacity-50"
          >
            {{ createMutation.isPending.value ? '创建中…' : '创建' }}
          </button>
        </div>
      </form>
    </BaseModal>

    <!-- Rename Node Modal -->
    <BaseModal
      :open="renameOpen"
      title="重命名知识板块"
      :subtitle="renameTarget ? `当前版本 v${renameTarget.version}` : ''"
      @close="renameOpen = false"
    >
      <form class="space-y-3" @submit.prevent="submitRename">
        <div>
          <label class="block text-xs font-medium text-[var(--text-secondary)]" for="node-rename-name">
            新名称
          </label>
          <input
            id="node-rename-name"
            v-model="renameName"
            type="text"
            maxlength="200"
            autofocus
            class="mt-1.5 w-full rounded-md border border-[var(--border-strong)] bg-[var(--bg-app)] px-3 py-1.5 text-sm text-[var(--text-primary)]"
          />
        </div>

        <p v-if="renameError" class="text-xs text-red-600 dark:text-red-400">
          {{ renameError }}
        </p>

        <div class="flex justify-end gap-2 pt-1">
          <button
            type="button"
            class="rounded-md border border-[var(--border-strong)] px-3 py-1.5 text-xs font-medium text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)]"
            @click="renameOpen = false"
          >
            取消
          </button>
          <button
            type="submit"
            :disabled="updateMutation.isPending.value"
            class="rounded-md bg-[var(--accent)] px-3 py-1.5 text-xs font-medium text-white hover:opacity-90 disabled:opacity-50"
          >
            {{ updateMutation.isPending.value ? '保存中…' : '保存' }}
          </button>
        </div>
      </form>
    </BaseModal>

    <!-- Move Node Modal -->
    <BaseModal
      :open="moveOpen"
      title="移动知识板块"
      :subtitle="moveTarget ? `将「${moveTarget.name}」及其子树移动到新归属` : ''"
      @close="moveOpen = false"
    >
      <form class="space-y-3" @submit.prevent="submitMove">
        <div>
          <label class="block text-xs font-medium text-[var(--text-secondary)]" for="node-move-parent">
            目标父节点
          </label>
          <select
            id="node-move-parent"
            v-model="moveParentId"
            class="mt-1.5 w-full rounded-md border border-[var(--border-strong)] bg-[var(--bg-app)] px-2.5 py-1.5 text-sm text-[var(--text-primary)]"
          >
            <option value="__ROOT__">顶层（Workspace 逻辑根）</option>
            <option
              v-for="opt in flatOptions"
              :key="opt.id"
              :value="opt.id"
            >
              {{ '　'.repeat(opt.depth) }}{{ opt.name
              }}{{
                moveTarget && (opt.id === moveTarget.id || moveDescendantIds.has(opt.id))
                  ? '（自身/后代，服务端将返回 409 环路拒绝）'
                  : ''
              }}
            </option>
          </select>
          <p class="mt-1.5 text-[11px] text-[var(--text-muted)]">
            后端采用 advisory lock + 递归环路检测 + 乐观锁，非法环路移动将返回 HTTP 409。
          </p>
        </div>

        <div
          v-if="moveError"
          role="alert"
          class="rounded-md border border-red-500/35 bg-red-500/10 p-2.5 text-xs text-red-600 dark:text-red-400"
        >
          {{ moveError }}
        </div>

        <div class="flex justify-end gap-2 pt-1">
          <button
            type="button"
            class="rounded-md border border-[var(--border-strong)] px-3 py-1.5 text-xs font-medium text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)]"
            @click="moveOpen = false"
          >
            取消
          </button>
          <button
            type="submit"
            :disabled="moveMutation.isPending.value"
            class="rounded-md bg-[var(--accent)] px-3 py-1.5 text-xs font-medium text-white hover:opacity-90 disabled:opacity-50"
          >
            {{ moveMutation.isPending.value ? '移动中…' : '确认移动' }}
          </button>
        </div>
      </form>
    </BaseModal>
  </div>
</template>
