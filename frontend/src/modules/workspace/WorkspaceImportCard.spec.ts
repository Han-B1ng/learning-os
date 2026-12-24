// @vitest-environment jsdom
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { afterEach, expect, it, vi } from 'vitest'
import { computed, createApp, nextTick, ref } from 'vue'
import { createPinia } from 'pinia'
import type { WorkspaceImportResponse, WorkspaceResponse } from '@/api/types'
import { importWorkspaceMarkdown } from '@/api/workspaces'
import { useWorkbenchStore } from '@/stores/workbench'
import WorkspaceImportCard from './WorkspaceImportCard.vue'

vi.mock('@/api/workspaces', () => ({ importWorkspaceMarkdown: vi.fn() }))

const isReadOnly = ref(false)
vi.mock('@/composables/useWorkspaceRole', () => ({
  useWorkspaceRole: () => ({
    readonly: computed(() => isReadOnly.value),
    canAdminister: computed(() => !isReadOnly.value),
  }),
}))

const workspace: WorkspaceResponse = {
  id: 'ws-1',
  icon: null,
  name: 'Knowledge',
  issuePrefix: 'LOS',
  version: 0,
  createdAt: '2026-12-21T00:00:00Z',
  updatedAt: '2026-12-21T00:00:00Z',
}

const previewPayload: WorkspaceImportResponse = {
  preview: true,
  nodesToCreate: 3,
  nodesCreated: 0,
  nodesReused: 1,
  tasksToCreate: 5,
  tasksCreated: 0,
  linksToCreate: 2,
  linksCreated: 0,
  skippedFiles: ['__MACOSX/._note.md'],
  items: [
    { path: 'Distributed', kind: 'node', name: 'Distributed', folderPath: '', reused: false },
    { path: 'Distributed/Raft.md', kind: 'task', name: 'Raft', folderPath: 'Distributed', reused: false },
  ],
}

const importPayload: WorkspaceImportResponse = {
  ...previewPayload,
  preview: false,
  nodesCreated: 3,
  tasksCreated: 5,
  linksCreated: 2,
}

const request = vi.mocked(importWorkspaceMarkdown)
let app: ReturnType<typeof createApp> | null = null

function mount() {
  const pinia = createPinia()
  const queryClient = new QueryClient()
  const invalidateSpy = vi.spyOn(queryClient, 'invalidateQueries').mockResolvedValue()
  const root = document.createElement('div')
  document.body.append(root)
  app = createApp(WorkspaceImportCard, { workspace })
    .use(pinia)
    .use(VueQueryPlugin, { queryClient })
  app.mount(root)
  return {
    root,
    invalidateSpy,
    toast: vi.spyOn(useWorkbenchStore(pinia), 'pushToast'),
  }
}

async function flushPromises() {
  await Promise.resolve()
  await Promise.resolve()
  await nextTick()
}

afterEach(() => {
  app?.unmount()
  app = null
  isReadOnly.value = false
  document.body.replaceChildren()
  vi.restoreAllMocks()
  request.mockReset()
})

it('runs dry-run preview on file selection and invalidates queries on confirm import', async () => {
  request.mockResolvedValueOnce(previewPayload).mockResolvedValueOnce(importPayload)
  const { root, invalidateSpy, toast } = mount()

  const input = root.querySelector('input[type="file"]') as HTMLInputElement
  const zipFile = new File(['zip-bytes'], 'MyVault.zip', { type: 'application/zip' })
  Object.defineProperty(input, 'files', { value: [zipFile], configurable: true })
  input.dispatchEvent(new Event('change'))
  await flushPromises()

  expect(request).toHaveBeenCalledTimes(1)
  expect(request.mock.calls[0]?.[0]).toBe('ws-1')
  expect(request.mock.calls[0]?.[1]).toBeInstanceOf(FormData)
  expect(request.mock.calls[0]?.[2]).toEqual({ preview: true })

  const previewEl = root.querySelector('[data-testid="import-preview"]')
  expect(previewEl?.textContent).toContain('新建节点')
  expect(previewEl?.textContent).toContain('3')
  expect(previewEl?.textContent).toContain('5')
  expect(previewEl?.textContent).toContain('已自动跳过 1 个非 Markdown 或系统文件')

  const confirmBtn = Array.from(root.querySelectorAll('button')).find((b) =>
    b.textContent?.includes('确认导入'),
  ) as HTMLButtonElement
  expect(confirmBtn).toBeTruthy()
  confirmBtn.click()
  await flushPromises()

  expect(request).toHaveBeenCalledTimes(2)
  expect(request.mock.calls[1]?.[2]).toEqual({ preview: false })
  expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ['workspaces', 'ws-1', 'tree'] })
  expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ['workspaces', 'ws-1', 'tasks'] })
  expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ['workspaces', 'ws-1', 'graph'] })
  expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ['workspaces', 'ws-1', 'inbox'] })
  expect(toast).toHaveBeenCalledWith('导入完成：新建 3 个节点、5 条任务、2 条关联', 'success')
})

it('hides the import card for read-only viewer role', () => {
  isReadOnly.value = true
  const { root } = mount()
  expect(root.querySelector('section')).toBeNull()
})

it('displays an alert when preview fails', async () => {
  request.mockRejectedValueOnce(new Error('Invalid archive'))
  const { root } = mount()

  const input = root.querySelector('input[type="file"]') as HTMLInputElement
  const badFile = new File(['bad'], 'broken.zip', { type: 'application/zip' })
  Object.defineProperty(input, 'files', { value: [badFile], configurable: true })
  input.dispatchEvent(new Event('change'))
  await flushPromises()

  const alert = root.querySelector('[role="alert"]')
  expect(alert).not.toBeNull()
})
