import { computed, toValue, type MaybeRefOrGetter } from 'vue'
import { useWorkspacesQuery } from '@/api/queries'
import { useWorkbenchStore } from '@/stores/workbench'

export function useWorkspaceRole(id?: MaybeRefOrGetter<string | null | undefined>) {
  const workbench = useWorkbenchStore()
  const workspaces = useWorkspacesQuery()
  const role = computed(() => {
    const workspaceId = id === undefined ? workbench.activeWorkspaceId : toValue(id)
    return workspaces.data.value?.find((workspace) => workspace.id === workspaceId)?.myRole
  })
  return {
    readonly: computed(() => role.value === 'viewer'),
    canAdminister: computed(() => role.value === undefined || role.value === 'owner' || role.value === 'admin'),
  }
}
