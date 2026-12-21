// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createApp, nextTick, type App } from 'vue'
import { createPinia } from 'pinia'
import BaseModal from './BaseModal.vue'
import ReviewSection from '@/modules/planning/ReviewSection.vue'
import NotionSettingsCard from '@/modules/integration/NotionSettingsCard.vue'
import NodeWorkflowPanel from '@/modules/integration/NodeWorkflowPanel.vue'

const mocks = vi.hoisted(() => ({
  createReview: vi.fn().mockResolvedValue({}),
  deleteReview: vi.fn().mockResolvedValue({}),
  upsertNotion: vi.fn().mockResolvedValue({}),
  disconnectNotion: vi.fn().mockResolvedValue({}),
  updateStatus: vi.fn().mockResolvedValue({}),
  createTemplate: vi.fn().mockResolvedValue({}),
  deleteTemplate: vi.fn().mockResolvedValue({}),
}))

vi.mock('@/modules/planning/queries', async () => {
  const { ref } = await import('vue')
  return {
    useReviewsQuery: () => ({
      data: ref([
        {
          id: 'rev-1',
          workspaceId: 'ws-1',
          taskId: 'task-1',
          nodeId: null,
          outcome: 'fuzzy',
          note: 'KV cache derivation',
          nextReviewDate: '2026-12-20',
          reviewedAt: '2026-12-10T02:00:00Z',
        },
      ]),
      isLoading: ref(false),
    }),
    useCreateReviewMutation: () => ({ mutateAsync: mocks.createReview, isPending: ref(false) }),
    useDeleteReviewMutation: () => ({ mutateAsync: mocks.deleteReview, isPending: ref(false) }),
  }
})

vi.mock('@/api/queries', async () => {
  const { ref } = await import('vue')
  return {
    useWorkspacesQuery: () => ({ data: ref([]) }),
    useNotionIntegrationStatusQuery: () => ({
      data: ref({
        connected: true,
        encryptionAvailable: true,
        externalWorkspaceName: 'Study Hub',
        maskedHint: 'ntn_••••1234',
        defaultParentPageId: '12345678-1234-1234-1234-1234567890ab',
      }),
      isLoading: ref(false),
    }),
    useUpsertNotionIntegrationMutation: () => ({ mutateAsync: mocks.upsertNotion, isPending: ref(false) }),
    useDisconnectNotionIntegrationMutation: () => ({ mutateAsync: mocks.disconnectNotion, isPending: ref(false) }),
    useEffectiveNodeWorkflowQuery: () => ({
      data: ref({
        nodeId: 'node-1',
        hasDirectOverride: true,
        effectiveScopeNodeId: 'node-1',
        effectiveScopeNodeName: 'Compilers',
        statuses: [
          { id: 'st-1', scopeNodeId: 'node-1', name: '精读中', color: '#2563eb', category: 'in_progress', sort: 1, isDefault: false },
          { id: 'st-2', scopeNodeId: 'node-1', name: '已复盘', color: '#16a34a', category: 'done', sort: 2, isDefault: false },
        ],
      }),
    }),
    useNodeTemplatesQuery: () => ({
      data: ref([
        {
          id: 'tpl-1',
          workspaceId: 'ws-1',
          nodeId: 'node-1',
          name: '论文精读模板',
          defaultPriority: 'high',
          descriptionTemplate: null,
          subtaskTitles: ['泛读', '精读'],
        },
      ]),
    }),
    useCreateNodeWorkflowOverrideMutation: () => ({ mutateAsync: vi.fn(), isPending: ref(false) }),
    useUpdateWorkflowStatusMutation: () => ({ mutateAsync: mocks.updateStatus, isPending: ref(false) }),
    useDeleteNodeWorkflowOverrideMutation: () => ({ mutateAsync: vi.fn(), isPending: ref(false) }),
    useCreateTemplateMutation: () => ({ mutateAsync: mocks.createTemplate, isPending: ref(false) }),
    useDeleteTemplateMutation: () => ({ mutateAsync: mocks.deleteTemplate, isPending: ref(false) }),
  }
})

let app: App | undefined

beforeEach(() => {
  HTMLDialogElement.prototype.showModal = function showModal() {
    this.setAttribute('open', '')
  }
  HTMLDialogElement.prototype.close = function close() {
    this.removeAttribute('open')
    this.dispatchEvent(new Event('close'))
  }
})

afterEach(() => {
  app?.unmount()
  document.body.replaceChildren()
  vi.clearAllMocks()
})

describe('Ergonomic BaseModal & cardized interactions', () => {
  it('applies size classes and scrollable body on BaseModal', async () => {
    const host = document.createElement('div')
    document.body.append(host)
    app = createApp(BaseModal, { open: true, title: '测试弹窗', size: 'lg' })
    app.mount(host)
    await nextTick()
    const dialog = document.body.querySelector('dialog.app-modal')!
    expect(dialog.classList.contains('app-modal--lg')).toBe(true)
    expect(dialog.hasAttribute('open')).toBe(true)
    expect(dialog.querySelector('.overflow-y-auto')).not.toBeNull()
  })

  it('opens ReviewSection composer in a lg modal and requires sm confirmation before deleting', async () => {
    const host = document.createElement('div')
    document.body.append(host)
    app = createApp(ReviewSection, { workspaceId: 'ws-1', taskId: 'task-1' })
    app.use(createPinia()).mount(host)
    await nextTick()

    // No inline form before clicking
    expect(host.querySelector('textarea')).toBeNull()

    // Click "+ 记一次复习" -> opens lg modal
    const addBtn = Array.from(host.querySelectorAll('button')).find((b) => b.textContent?.includes('记一次复习'))!
    addBtn.click()
    await nextTick()
    const lgDialog = document.body.querySelector('dialog.app-modal--lg[open]')!
    expect(lgDialog).not.toBeNull()
    expect(lgDialog.textContent).toContain('记录费曼复习与温习计划')

    // Click delete icon -> does NOT immediately delete, opens sm confirmation modal
    const delBtn = host.querySelector<HTMLButtonElement>('button[aria-label="删除复习记录"]')!
    delBtn.click()
    await nextTick()
    expect(mocks.deleteReview).not.toHaveBeenCalled()
    const smDialog = document.body.querySelector('dialog.app-modal--sm[open]')!
    expect(smDialog).not.toBeNull()
    const confirmBtn = Array.from(smDialog.querySelectorAll('button')).find((b) => b.textContent?.includes('确认删除'))!
    confirmBtn.click()
    await nextTick()
    expect(mocks.deleteReview).toHaveBeenCalledOnce()
  })

  it('keeps NotionSettingsCard compact and opens modals for config update and disconnect confirmation', async () => {
    const host = document.createElement('div')
    document.body.append(host)
    app = createApp(NotionSettingsCard, { workspaceId: 'ws-1' })
    app.use(createPinia()).mount(host)
    await nextTick()

    // Compact summary card without inline password input
    expect(host.querySelector('input[type="password"]')).toBeNull()
    expect(host.textContent).toContain('Study Hub')
    expect(host.textContent).toContain('ntn_••••1234')

    // Click "断开连接" -> opens sm confirmation modal instead of immediate disconnect
    const disconnectBtn = Array.from(host.querySelectorAll('button')).find((b) => b.textContent?.includes('断开连接'))!
    disconnectBtn.click()
    await nextTick()
    expect(mocks.disconnectNotion).not.toHaveBeenCalled()
    const smDialog = document.body.querySelector('dialog.app-modal--sm[open]')!
    expect(smDialog).not.toBeNull()
    const confirmBtn = Array.from(smDialog.querySelectorAll('button')).find((b) => b.textContent?.includes('确认断开'))!
    confirmBtn.click()
    await nextTick()
    expect(mocks.disconnectNotion).toHaveBeenCalledOnce()
  })

  it('uses dual tabs and batch dirty-save in NodeWorkflowPanel', async () => {
    const host = document.createElement('div')
    document.body.append(host)
    app = createApp(NodeWorkflowPanel, { workspaceId: 'ws-1', nodeId: 'node-1', nodeName: 'Compilers' })
    app.use(createPinia()).mount(host)
    await nextTick()

    host.querySelector<HTMLButtonElement>('button')!.click()
    await nextTick()
    const dialog = document.body.querySelector('dialog.app-modal--lg[open]')!
    expect(dialog).not.toBeNull()

    // Edit status name and click unified "保存更改"
    const nameInput = dialog.querySelector<HTMLInputElement>('input[type="text"]')!
    nameInput.value = '深度研读'
    nameInput.dispatchEvent(new Event('input'))
    await nextTick()

    const saveBtn = Array.from(dialog.querySelectorAll('button')).find((b) => b.textContent?.includes('保存更改'))!
    saveBtn.click()
    await vi.waitFor(() => expect(mocks.updateStatus).toHaveBeenCalledOnce())

    // Switch to templates tab -> template list shown, creator hidden until clicking "+ 新建板块模板"
    const tplTab = Array.from(dialog.querySelectorAll('[role="tab"]')).find((b) => b.textContent?.includes('板块任务模板')) as HTMLButtonElement
    tplTab.click()
    await nextTick()
    expect(dialog.textContent).toContain('论文精读模板')
    expect(dialog.querySelector('form')).toBeNull()

    const newTplBtn = Array.from(dialog.querySelectorAll('button')).find((b) => b.textContent?.includes('新建板块模板'))!
    newTplBtn.click()
    await nextTick()
    expect(dialog.querySelector('form')).not.toBeNull()
  })
})
