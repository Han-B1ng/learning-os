import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const taskIdPattern = /^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i

export function useTaskPanel() {
  const route = useRoute()
  const router = useRouter()
  return computed<string | null>({
    get: () => typeof route.query.task === 'string' && taskIdPattern.test(route.query.task) ? route.query.task : null,
    set: (id) => {
      if ((route.query.task ?? null) === id) return
      void router.replace({ query: { ...route.query, task: id ?? undefined } })
    },
  })
}
