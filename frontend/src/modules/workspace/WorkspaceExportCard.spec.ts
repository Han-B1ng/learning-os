// @vitest-environment jsdom
import { afterEach, expect, it, vi } from 'vitest'
import { createApp, nextTick } from 'vue'
import { createPinia } from 'pinia'
import type { WorkspaceResponse } from '@/api/types'
import { exportWorkspace } from '@/api/workspaces'
import { useWorkbenchStore } from '@/stores/workbench'
import WorkspaceExportCard from './WorkspaceExportCard.vue'

vi.mock('@/api/workspaces', () => ({ exportWorkspace: vi.fn() }))

const workspace: WorkspaceResponse = {
  id: 'ws-1', icon: null, name: 'Knowledge', issuePrefix: 'LOS', version: 0,
  createdAt: '2026-12-21T00:00:00Z', updatedAt: '2026-12-21T00:00:00Z',
}
const request = vi.mocked(exportWorkspace)
let app: ReturnType<typeof createApp>

function mount() {
  const pinia = createPinia()
  const root = document.createElement('div')
  document.body.append(root)
  app = createApp(WorkspaceExportCard, { workspace }).use(pinia)
  app.mount(root)
  return { button: root.querySelector('button')!, toast: vi.spyOn(useWorkbenchStore(pinia), 'pushToast') }
}

afterEach(() => {
  app.unmount()
  document.body.replaceChildren()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
  vi.useRealTimers()
  request.mockReset()
})

it('downloads the Blob with the server filename and revokes its object URL', async () => {
  vi.useFakeTimers()
  const blob = new Blob(['archive'])
  const createObjectURL = vi.fn(() => 'blob:https://example.org/export')
  const revokeObjectURL = vi.fn()
  vi.stubGlobal('URL', class extends URL {
    static createObjectURL = createObjectURL
    static revokeObjectURL = revokeObjectURL
  })
  let finish!: (result: Awaited<ReturnType<typeof exportWorkspace>>) => void
  request.mockImplementationOnce(() => new Promise(resolve => { finish = resolve }))
  let downloaded = ''
  vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
    downloaded = this.download
  })
  const { button, toast } = mount()

  button.click()
  await nextTick()
  expect(button.disabled).toBe(true)
  expect(request).toHaveBeenCalledExactlyOnceWith('ws-1')
  finish({ blob, disposition: 'attachment; filename="learning-export.zip"' })
  await Promise.resolve()
  await nextTick()
  expect(createObjectURL).toHaveBeenCalledWith(blob)
  expect(downloaded).toBe('learning-export.zip')
  expect(toast).toHaveBeenCalledWith('已开始下载 Markdown 归档', 'success')
  expect(button.disabled).toBe(false)
  await vi.advanceTimersByTimeAsync(30_000)
  expect(revokeObjectURL).toHaveBeenCalledWith('blob:https://example.org/export')
})

it('reports an export failure and restores the download control', async () => {
  request.mockRejectedValueOnce(new Error('request failed'))
  const { button, toast } = mount()
  button.click()
  await Promise.resolve()
  await nextTick()
  expect(toast).toHaveBeenCalledWith('无法导出工作空间，请稍后重试', 'error')
  expect(button.disabled).toBe(false)
})
