<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  Archive,
  ArchiveRestore,
  ArrowUpRight,
  Check,
  FileText,
  Globe,
  Link2,
  Pencil,
  Plus,
  Trash2,
  X,
} from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import { normalizeApiError } from '@/api/client'
import {
  useAddTaskDependencyMutation,
  useAddTaskLinkedNodeMutation,
  useArchiveTaskMutation,
  useCreateResourceMutation,
  useCreateTaskMutation,
  useDeleteResourceMutation,
  useRemoveTaskDependencyMutation,
  useRemoveTaskLinkedNodeMutation,
  useResourcesQuery,
  useTaskDetailQuery,
  useTasksQuery,
  useTrashTaskMutation,
  useUnarchiveTaskMutation,
  useUpdateTaskMutation,
} from '@/api/queries'
import type { TaskPriority, TaskResponse, UUID, WorkflowStatusResponse } from '@/api/types'
import type { FlatTreeOption } from '@/modules/tree/treeUtils'
import { useWorkbenchStore } from '@/stores/workbench'
import { PRIORITY_META, PRIORITY_ORDER, statusCategoryColorVar } from './taskGrouping'
import WikilinkText from './WikilinkText.vue'
import WikilinkTextarea from './WikilinkTextarea.vue'

const props = defineProps<{
  workspaceId: UUID
  taskId: UUID | null
  statuses: WorkflowStatusResponse[]
  nodes: FlatTreeOption[]
}>()

const emit = defineEmits<{
  close: []
  selectTask: [taskId: UUID]
}>()

const router = useRouter()
const store = useWorkbenchStore()

const trashing = ref(false)

const detailQuery = useTaskDetailQuery(
  () => props.workspaceId,
  () => (trashing.value ? null : props.taskId),
)
const resourcesQuery = useResourcesQuery(
  () => (props.taskId ? props.workspaceId : null),
  () => (props.taskId ? { taskId: props.taskId } : {}),
)
const allTasksQuery = useTasksQuery(
  () => (props.taskId ? props.workspaceId : null),
  () => ({ includeInbox: false }),
)

const updateTask = useUpdateTaskMutation()
const createTask = useCreateTaskMutation()
const addDep = useAddTaskDependencyMutation()
const removeDep = useRemoveTaskDependencyMutation()
const addLinkedNode = useAddTaskLinkedNodeMutation()
const removeLinkedNode = useRemoveTaskLinkedNodeMutation()
const createResource = useCreateResourceMutation()
const deleteResource = useDeleteResourceMutation()
const archiveTask = useArchiveTaskMutation()
const unarchiveTask = useUnarchiveTaskMutation()
const trashTask = useTrashTaskMutation()

const detail = computed(() => detailQuery.data.value ?? null)
const resources = computed(() => resourcesQuery.data.value ?? [])
const currentStatus = computed(() => props.statuses.find((s) => s.id === detail.value?.statusId))
const doneStatus = computed(() => props.statuses.find((s) => s.category === 'done'))
const todoStatus = computed(
  () => props.statuses.find((s) => s.category === 'todo') ?? props.statuses.find((s) => s.category === 'backlog'),
)

const nodePathLabel = computed(() => {
  if (!detail.value?.nodeId) return '收件箱'
  return props.nodes.find((n) => n.id === detail.value?.nodeId)?.name ?? detail.value.nodeName ?? '知识板块'
})

// Title editing
const titleDraft = ref('')
const editingTitle = ref(false)

// Dates
const startDateDraft = ref('')
const dueDateDraft = ref('')
const dateError = ref('')

// Description (Markdown + [[wikilinks]])
const editingDesc = ref(false)
const descDraft = ref('')

// Dependency picker
const depPickerOpen = ref(false)
const depQuery = ref('')
const depError = ref('')

// Subtask creation
const subtaskOpen = ref(false)
const subtaskDraft = ref('')

// Linked node picker
const nodePickerOpen = ref(false)
const linkNodeId = ref('')

// Resource creation
const resourceOpen = ref(false)
const resourceTitle = ref('')
const resourceUrl = ref('')
const resourceType = ref<'link' | 'note'>('link')

watch(
  detail,
  (next) => {
    if (!next) return
    if (!editingTitle.value) titleDraft.value = next.title
    if (!editingDesc.value) descDraft.value = next.description ?? ''
    startDateDraft.value = next.startDate ?? ''
    dueDateDraft.value = next.dueDate ?? ''
    dateError.value = ''
  },
  { immediate: true },
)

watch(
  () => props.taskId,
  () => {
    editingTitle.value = false
    editingDesc.value = false
    depPickerOpen.value = false
    depQuery.value = ''
    depError.value = ''
    subtaskOpen.value = false
    subtaskDraft.value = ''
    nodePickerOpen.value = false
    linkNodeId.value = ''
    resourceOpen.value = false
    resourceTitle.value = ''
    resourceUrl.value = ''
    dateError.value = ''
  },
)

const subtaskStats = computed(() => {
  const subs = detail.value?.subtasks ?? []
  const doneIds = new Set(props.statuses.filter((s) => s.category === 'done').map((s) => s.id))
  const doneCount = subs.filter((s) => doneIds.has(s.statusId)).length
  return { done: doneCount, total: subs.length }
})

const depCandidates = computed(() => {
  const current = detail.value
  if (!current) return []
  const existing = new Set(current.blockedBy.map((b) => b.id))
  const q = depQuery.value.trim().toLowerCase()
  return (allTasksQuery.data.value ?? [])
    .filter((t) => {
      if (t.id === current.id || t.parentTaskId || t.archivedAt || existing.has(t.id)) return false
      if (!q) return true
      return t.title.toLowerCase().includes(q) || t.identifier.toLowerCase().includes(q)
    })
    .slice(0, 8)
})

const availableLinkNodes = computed(() => {
  const current = detail.value
  if (!current) return []
  const linked = new Set(current.linkedNodes.map((n) => n.nodeId))
  if (current.nodeId) linked.add(current.nodeId)
  return props.nodes.filter((row) => !linked.has(row.id))
})

async function saveTitle() {
  const current = detail.value
  editingTitle.value = false
  if (!current) return
  const trimmed = titleDraft.value.trim()
  if (!trimmed || trimmed === current.title) {
    titleDraft.value = current.title
    return
  }
  try {
    await updateTask.mutateAsync({
      workspaceId: props.workspaceId,
      taskId: current.id,
      payload: { title: trimmed, version: current.version },
    })
  } catch (err) {
    titleDraft.value = current.title
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function changeStatus(statusId: UUID) {
  const current = detail.value
  if (!current || current.statusId === statusId) return
  try {
    await updateTask.mutateAsync({
      workspaceId: props.workspaceId,
      taskId: current.id,
      payload: { statusId, version: current.version },
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function changePriority(priority: TaskPriority) {
  const current = detail.value
  if (!current || current.priority === priority) return
  try {
    await updateTask.mutateAsync({
      workspaceId: props.workspaceId,
      taskId: current.id,
      payload: { priority, version: current.version },
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function saveDates() {
  const current = detail.value
  if (!current) return
  const start = startDateDraft.value || null
  const due = dueDateDraft.value || null
  if (start && due && start > due) {
    dateError.value = '开始日期不能晚于截止日期'
    return
  }
  dateError.value = ''
  if (start === (current.startDate ?? null) && due === (current.dueDate ?? null)) return
  try {
    await updateTask.mutateAsync({
      workspaceId: props.workspaceId,
      taskId: current.id,
      payload: { startDate: start, dueDate: due, version: current.version },
    })
  } catch (err) {
    dateError.value = normalizeApiError(err).message
  }
}

async function saveDescription() {
  const current = detail.value
  if (!current) return
  const nextVal = descDraft.value.trim() || null
  editingDesc.value = false
  if (nextVal === (current.description ?? null)) return
  try {
    await updateTask.mutateAsync({
      workspaceId: props.workspaceId,
      taskId: current.id,
      payload: { description: nextVal, version: current.version },
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleAddDependency(blockerTaskId: UUID) {
  const current = detail.value
  if (!current || addDep.isPending.value) return
  depError.value = ''
  try {
    await addDep.mutateAsync({
      workspaceId: props.workspaceId,
      args: [current.id, { blockerTaskId }],
    })
    depQuery.value = ''
    depPickerOpen.value = false
    store.pushToast('已添加先修依赖', 'success')
  } catch (err) {
    const normalized = normalizeApiError(err)
    depError.value =
      normalized.status === 409
        ? '无法添加：该依赖会导致自阻塞或形成循环依赖。'
        : normalized.message
  }
}

async function handleRemoveDependency(blockerTaskId: UUID) {
  const current = detail.value
  if (!current) return
  try {
    await removeDep.mutateAsync({
      workspaceId: props.workspaceId,
      args: [current.id, blockerTaskId],
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

function isSubtaskDone(sub: TaskResponse): boolean {
  return props.statuses.find((s) => s.id === sub.statusId)?.category === 'done'
}

async function toggleSubtask(sub: TaskResponse) {
  const nextStatus = isSubtaskDone(sub) ? todoStatus.value : doneStatus.value
  if (!nextStatus) return
  try {
    await updateTask.mutateAsync({
      workspaceId: props.workspaceId,
      taskId: sub.id,
      payload: { statusId: nextStatus.id, version: sub.version },
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function submitSubtask() {
  const current = detail.value
  const title = subtaskDraft.value.trim()
  if (!current || !title || createTask.isPending.value) return
  try {
    await createTask.mutateAsync({
      workspaceId: props.workspaceId,
      payload: {
        title,
        nodeId: current.nodeId,
        parentTaskId: current.id,
        statusId: todoStatus.value?.id,
      },
    })
    subtaskDraft.value = ''
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleTrashSubtask(sub: TaskResponse) {
  try {
    await trashTask.mutateAsync({
      workspaceId: props.workspaceId,
      args: [sub.id, { version: sub.version }],
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleAddLinkedNode() {
  const current = detail.value
  if (!current || !linkNodeId.value) return
  try {
    await addLinkedNode.mutateAsync({
      workspaceId: props.workspaceId,
      args: [current.id, { nodeId: linkNodeId.value }],
    })
    linkNodeId.value = ''
    nodePickerOpen.value = false
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleRemoveLinkedNode(nodeId: UUID) {
  const current = detail.value
  if (!current) return
  try {
    await removeLinkedNode.mutateAsync({
      workspaceId: props.workspaceId,
      args: [current.id, nodeId],
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function submitResource() {
  const current = detail.value
  const title = resourceTitle.value.trim()
  const url = resourceUrl.value.trim()
  if (!current || !title || !url) return
  try {
    await createResource.mutateAsync({
      workspaceId: props.workspaceId,
      args: [
        {
          taskId: current.id,
          title,
          url,
          resourceType: resourceType.value,
        },
      ],
    })
    resourceTitle.value = ''
    resourceUrl.value = ''
    resourceOpen.value = false
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleDeleteResource(resourceId: UUID) {
  try {
    await deleteResource.mutateAsync({
      workspaceId: props.workspaceId,
      args: [resourceId],
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleToggleArchive() {
  const current = detail.value
  if (!current) return
  try {
    if (current.archivedAt) {
      await unarchiveTask.mutateAsync({
        workspaceId: props.workspaceId,
        args: [current.id, { version: current.version }],
      })
      store.pushToast('已取消归档', 'success')
    } else {
      await archiveTask.mutateAsync({
        workspaceId: props.workspaceId,
        args: [current.id, { version: current.version }],
      })
      store.pushToast('已归档任务', 'success')
    }
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleTrash() {
  const current = detail.value
  if (!current) return
  trashing.value = true
  try {
    await trashTask.mutateAsync({
      workspaceId: props.workspaceId,
      args: [current.id, { version: current.version }],
    })
    store.pushToast('已移入回收站', 'success')
    emit('close')
  } catch (err) {
    trashing.value = false
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}
</script>

<template>
  <aside
    v-if="taskId"
    class="task-drawer wb-drawer"
    aria-label="任务详情抽屉"
  >
    <div v-if="detailQuery.isLoading.value" class="p-5 text-xs text-[var(--text-muted)]" role="status">
      正在加载任务详情…
    </div>
    <div v-else-if="detailQuery.isError.value" class="p-5 grid gap-2" role="alert">
      <p class="wb-error text-xs">{{ normalizeApiError(detailQuery.error.value).message }}</p>
      <div class="flex gap-2">
        <button type="button" class="wb-button" @click="detailQuery.refetch()">重试</button>
        <button type="button" class="wb-button" @click="emit('close')">关闭</button>
      </div>
    </div>
    <template v-else-if="detail">
      <div class="task-drawer-scroll">
        <!-- Header -->
        <div class="flex items-center justify-between gap-2 text-xs text-[var(--text-muted)]">
          <div class="min-w-0 truncate">
            <span>{{ nodePathLabel }}</span>
            <span class="mx-1">/</span>
            <span class="font-mono tabular-nums">{{ detail.identifier }}</span>
          </div>
          <button type="button" class="wb-icon" aria-label="关闭任务详情" @click="emit('close')">
            <X class="size-4" />
          </button>
        </div>

        <!-- Title -->
        <div class="mt-2.5">
          <input
            v-if="editingTitle"
            v-model="titleDraft"
            class="wb-field w-full text-[16px] font-semibold"
            maxlength="300"
            aria-label="任务标题"
            autofocus
            @blur="saveTitle"
            @keydown.enter="saveTitle"
            @keydown.escape="editingTitle = false; titleDraft = detail.title"
          />
          <button
            v-else
            type="button"
            class="group flex w-full items-start gap-1.5 rounded-md text-left hover:bg-[var(--bg-surface-hover)] p-1 -m-1"
            @click="editingTitle = true"
          >
            <h2 class="min-w-0 flex-1 break-words text-[17px] leading-6 font-semibold text-[var(--text-primary)]">
              {{ detail.title }}
            </h2>
            <Pencil class="mt-1 size-3.5 shrink-0 text-[var(--text-muted)] opacity-0 group-hover:opacity-100" />
          </button>
        </div>

        <!-- Properties pills: Status + Priority -->
        <div class="mt-3 flex flex-wrap items-center gap-1.5">
          <label class="drawer-pill" aria-label="任务状态">
            <span
              class="status-dot"
              :style="{ backgroundColor: statusCategoryColorVar(currentStatus?.category) }"
            />
            <select
              :value="detail.statusId"
              class="drawer-pill-select"
              aria-label="切换任务状态"
              @change="changeStatus(($event.target as HTMLSelectElement).value)"
            >
              <option v-for="st in statuses" :key="st.id" :value="st.id">{{ st.name }}</option>
            </select>
          </label>

          <label class="drawer-pill" aria-label="任务优先级">
            <select
              :value="detail.priority"
              class="drawer-pill-select"
              aria-label="切换任务优先级"
              :style="{ color: PRIORITY_META[detail.priority].colorVar }"
              @change="changePriority(($event.target as HTMLSelectElement).value as TaskPriority)"
            >
              <option v-for="p in PRIORITY_ORDER" :key="p" :value="p">{{ PRIORITY_META[p].label }}</option>
            </select>
          </label>

          <span v-if="detail.archivedAt" class="drawer-pill text-[var(--text-muted)]">已归档</span>
        </div>

        <!-- Dates -->
        <div class="mt-3 grid grid-cols-2 gap-2">
          <label class="grid gap-1 text-[11px] text-[var(--text-muted)]">
            <span>开始日期</span>
            <input
              v-model="startDateDraft"
              type="date"
              class="wb-field h-7 px-2 py-0.5 text-xs tabular-nums"
              aria-label="开始日期"
              @change="saveDates"
            />
          </label>
          <label class="grid gap-1 text-[11px] text-[var(--text-muted)]">
            <span>截止日期</span>
            <input
              v-model="dueDateDraft"
              type="date"
              class="wb-field h-7 px-2 py-0.5 text-xs tabular-nums"
              aria-label="截止日期"
              @change="saveDates"
            />
          </label>
        </div>
        <p v-if="dateError" class="wb-error mt-1.5 text-xs" role="alert">{{ dateError }}</p>

        <!-- Learning Goal / Notes (Markdown + [[wikilinks]]) -->
        <section class="drawer-section">
          <div class="drawer-section-head">
            <h3>学习目标 / 备注</h3>
            <button
              v-if="!editingDesc"
              type="button"
              class="wb-icon size-6!"
              aria-label="编辑学习目标与备注"
              @click="editingDesc = true"
            >
              <Pencil class="size-3.5" />
            </button>
          </div>
          <div v-if="editingDesc" class="mt-2 grid gap-2">
            <WikilinkTextarea
              v-model="descDraft"
              :nodes="nodes"
              :rows="4"
              aria-label="编辑学习目标与备注"
              placeholder="输入学习目标、关键点或输入 [[ 引用板块…"
              @save="saveDescription"
              @cancel="editingDesc = false; descDraft = detail.description ?? ''"
            />
            <div class="flex items-center justify-between text-[11px] text-[var(--text-muted)]">
              <span>输入 [[ 关联板块</span>
              <div class="flex gap-1.5">
                <button type="button" class="wb-button" @click="editingDesc = false; descDraft = detail.description ?? ''">
                  取消
                </button>
                <button type="button" class="wb-button wb-primary" @click="saveDescription">保存</button>
              </div>
            </div>
          </div>
          <div
            v-else
            class="mt-2 cursor-text rounded-md p-1 -m-1 text-[13px] hover:bg-[var(--bg-surface-hover)]"
            @click="editingDesc = true"
          >
            <WikilinkText
              :text="detail.description"
              :nodes="nodes"
              empty-placeholder="点击记录学习目标、关键点或 [[关联板块]]…"
            />
          </div>
        </section>

        <!-- Prerequisite Dependencies: Blocked by -->
        <section class="drawer-section">
          <div class="drawer-section-head">
            <h3 class="flex items-center gap-1.5">
              先修依赖 · Blocked by
            </h3>
            <button
              type="button"
              class="wb-icon size-6!"
              aria-label="添加先修依赖"
              @click="depPickerOpen = !depPickerOpen; depError = ''"
            >
              <Plus class="size-3.5" />
            </button>
          </div>

          <ul v-if="detail.blockedBy.length" class="mt-2 grid gap-1.5">
            <li
              v-for="blocker in detail.blockedBy"
              :key="blocker.id"
              class="flex items-center gap-1.5 rounded-md bg-[var(--bg-surface-subtle)] px-2 py-1 text-xs"
            >
              <span
                v-if="blocker.statusCategory !== 'done' && blocker.statusCategory !== 'canceled'"
                class="blocked-pill shrink-0"
              >
                <span class="blocked-dot" /> Blocked
              </span>
              <button
                type="button"
                class="min-w-0 flex-1 truncate text-left text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
                @click="emit('selectTask', blocker.id)"
              >
                <span class="font-mono text-[11px] text-[var(--text-muted)]">{{ blocker.identifier }}</span>
                <span class="mx-1">·</span>
                <span>{{ blocker.title }}</span>
              </button>
              <button
                type="button"
                class="wb-icon size-5!"
                :aria-label="`移除先修依赖 ${blocker.identifier}`"
                @click="handleRemoveDependency(blocker.id)"
              >
                <X class="size-3" />
              </button>
            </li>
          </ul>
          <p v-else-if="!depPickerOpen" class="mt-1.5 text-xs text-[var(--text-muted)]">无先修阻塞任务</p>

          <div v-if="depPickerOpen" class="mt-2 grid gap-1.5">
            <input
              v-model="depQuery"
              class="wb-field h-7 text-xs"
              placeholder="搜索同空间任务编号或标题…"
              aria-label="搜索先修任务"
            />
            <ul v-if="depCandidates.length" class="max-h-36 overflow-auto rounded-md border border-[var(--border-subtle)] p-1">
              <li v-for="cand in depCandidates" :key="cand.id">
                <button
                  type="button"
                  class="wb-row w-full text-xs"
                  :disabled="addDep.isPending.value"
                  @click="handleAddDependency(cand.id)"
                >
                  <span class="font-mono text-[11px] text-[var(--text-muted)]">{{ cand.identifier }}</span>
                  <span class="truncate">{{ cand.title }}</span>
                </button>
              </li>
            </ul>
            <p v-else class="text-xs text-[var(--text-muted)]">没有可添加的同空间任务</p>
            <p v-if="depError" class="wb-error text-xs" role="alert">{{ depError }}</p>
          </div>
        </section>

        <!-- Single-level Subtasks -->
        <section v-if="!detail.parentTaskId" class="drawer-section">
          <div class="drawer-section-head">
            <div class="flex items-center gap-2">
              <h3>子任务</h3>
              <span v-if="subtaskStats.total" class="wb-badge font-mono tabular-nums text-[11px] py-0.5!">
                {{ subtaskStats.done }}/{{ subtaskStats.total }}
              </span>
            </div>
            <button
              type="button"
              class="wb-icon size-6!"
              aria-label="新建子任务"
              @click="subtaskOpen = !subtaskOpen"
            >
              <Plus class="size-3.5" />
            </button>
          </div>

          <ul v-if="detail.subtasks.length" class="mt-2 grid gap-1">
            <li
              v-for="sub in detail.subtasks"
              :key="sub.id"
              class="group flex items-center gap-2 rounded-md px-1 py-1 hover:bg-[var(--bg-surface-hover)]"
            >
              <button
                type="button"
                class="task-check"
                :class="{ 'is-checked': isSubtaskDone(sub) }"
                :aria-label="isSubtaskDone(sub) ? `恢复子任务 ${sub.title}` : `完成子任务 ${sub.title}`"
                @click="toggleSubtask(sub)"
              >
                <Check v-if="isSubtaskDone(sub)" class="size-3" :stroke-width="2.5" />
              </button>
              <span
                class="min-w-0 flex-1 truncate text-[13px]"
                :class="{ 'line-through text-[var(--text-muted)]': isSubtaskDone(sub) }"
              >
                {{ sub.title }}
              </span>
              <button
                type="button"
                class="wb-icon size-5! opacity-0 group-hover:opacity-100"
                :aria-label="`删除子任务 ${sub.title}`"
                @click="handleTrashSubtask(sub)"
              >
                <X class="size-3" />
              </button>
            </li>
          </ul>
          <p v-else-if="!subtaskOpen" class="mt-1.5 text-xs text-[var(--text-muted)]">暂无子任务</p>

          <form v-if="subtaskOpen" class="mt-2 flex gap-1.5" @submit.prevent="submitSubtask">
            <input
              v-model="subtaskDraft"
              class="wb-field h-7 min-w-0 flex-1 text-xs"
              maxlength="300"
              placeholder="输入子任务标题，Enter 添加…"
              aria-label="子任务标题"
            />
            <button type="submit" class="wb-button wb-primary" :disabled="!subtaskDraft.trim() || createTask.isPending.value">
              添加
            </button>
          </form>
        </section>

        <!-- Linked Nodes -->
        <section class="drawer-section">
          <div class="drawer-section-head">
            <h3>关联板块</h3>
            <button
              type="button"
              class="wb-icon size-6!"
              aria-label="添加关联板块"
              @click="nodePickerOpen = !nodePickerOpen"
            >
              <Plus class="size-3.5" />
            </button>
          </div>

          <ul v-if="detail.linkedNodes.length" class="mt-2 grid gap-1">
            <li
              v-for="ln in detail.linkedNodes"
              :key="ln.nodeId"
              class="flex items-center gap-2 rounded-md px-1 py-1 hover:bg-[var(--bg-surface-hover)]"
            >
              <button
                type="button"
                class="flex min-w-0 flex-1 items-center gap-1.5 text-left text-[13px] text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
                @click="router.push({ name: 'node', params: { nodeId: ln.nodeId } })"
              >
                <Link2 class="size-3.5 shrink-0 text-[var(--text-muted)]" />
                <span class="truncate">{{ ln.nodeName }}</span>
              </button>
              <button
                type="button"
                class="wb-icon size-5!"
                :aria-label="`移除关联板块 ${ln.nodeName}`"
                @click="handleRemoveLinkedNode(ln.nodeId)"
              >
                <X class="size-3" />
              </button>
            </li>
          </ul>
          <p v-else-if="!nodePickerOpen" class="mt-1.5 text-xs text-[var(--text-muted)]">暂无关联板块</p>

          <form v-if="nodePickerOpen" class="mt-2 flex gap-1.5" @submit.prevent="handleAddLinkedNode">
            <select v-model="linkNodeId" class="wb-field h-7 min-w-0 flex-1 text-xs" aria-label="选择关联板块">
              <option value="">选择板块…</option>
              <option v-for="row in availableLinkNodes" :key="row.id" :value="row.id">{{ row.pathLabel }}</option>
            </select>
            <button type="submit" class="wb-button wb-primary" :disabled="!linkNodeId || addLinkedNode.isPending.value">
              关联
            </button>
          </form>
        </section>

        <!-- Learning Resources / Notes -->
        <section class="drawer-section">
          <div class="drawer-section-head">
            <h3>学习资料 / 笔记</h3>
            <button
              type="button"
              class="wb-icon size-6!"
              aria-label="添加学习资料"
              @click="resourceOpen = !resourceOpen"
            >
              <Plus class="size-3.5" />
            </button>
          </div>

          <ul v-if="resources.length" class="mt-2 grid gap-1">
            <li
              v-for="res in resources"
              :key="res.id"
              class="flex items-center gap-1.5 rounded-md px-1 py-1 hover:bg-[var(--bg-surface-hover)]"
            >
              <component
                :is="res.resourceType === 'note' ? FileText : Globe"
                class="size-3.5 shrink-0 text-[var(--text-muted)]"
              />
              <a
                :href="res.url"
                target="_blank"
                rel="noopener noreferrer"
                class="flex min-w-0 flex-1 items-center gap-1 text-[13px] text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
              >
                <span class="truncate">{{ res.title }}</span>
                <ArrowUpRight class="size-3 shrink-0 text-[var(--text-muted)]" />
              </a>
              <button
                type="button"
                class="wb-icon size-5!"
                :aria-label="`删除资料 ${res.title}`"
                @click="handleDeleteResource(res.id)"
              >
                <X class="size-3" />
              </button>
            </li>
          </ul>
          <p v-else-if="!resourceOpen" class="mt-1.5 text-xs text-[var(--text-muted)]">暂无学习资料</p>

          <form v-if="resourceOpen" class="mt-2 grid gap-1.5" @submit.prevent="submitResource">
            <input v-model="resourceTitle" class="wb-field h-7 text-xs" placeholder="资料标题" required aria-label="资料标题" />
            <input v-model="resourceUrl" type="url" class="wb-field h-7 text-xs" placeholder="https://…" required aria-label="资料链接" />
            <div class="flex items-center justify-between gap-2">
              <select v-model="resourceType" class="wb-field h-7 text-xs" aria-label="资料类型">
                <option value="link">外部链接</option>
                <option value="note">笔记</option>
              </select>
              <button type="submit" class="wb-button wb-primary" :disabled="createResource.isPending.value">保存</button>
            </div>
          </form>
        </section>
      </div>

      <!-- Footer Lifecycle Actions -->
      <footer class="task-drawer-footer">
        <button type="button" class="wb-button" @click="handleToggleArchive">
          <ArchiveRestore v-if="detail.archivedAt" class="size-3.5" />
          <Archive v-else class="size-3.5" />
          {{ detail.archivedAt ? '取消归档' : '归档' }}
        </button>
        <button type="button" class="wb-button wb-error" @click="handleTrash">
          <Trash2 class="size-3.5" />
          移入回收站
        </button>
      </footer>
    </template>
  </aside>
</template>
