<script setup lang="ts">
import { useQuery } from '@tanstack/vue-query'
import { fetchHealth } from '@/api/health'
import { useAppStore } from '@/stores/app'

const appStore = useAppStore()

const { data, isPending, isError, error, refetch, isFetching } = useQuery({
  queryKey: ['system', 'health'],
  queryFn: fetchHealth,
  retry: false,
})
</script>

<template>
  <main class="mx-auto flex min-h-screen max-w-xl flex-col justify-center px-6 py-12">
    <section class="rounded-xl border border-slate-200 bg-white p-6 shadow-xs">
      <div class="flex items-center justify-between gap-4">
        <div>
          <h1 class="text-xl font-semibold text-slate-900">{{ appStore.appName }}</h1>
          <p class="mt-1 text-sm text-slate-500">Stage 0 Foundation · Backend Health Check</p>
        </div>
        <button
          type="button"
          class="rounded-md border border-slate-300 bg-white px-3 py-1.5 text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
          :disabled="isFetching"
          @click="() => refetch()"
        >
          {{ isFetching ? 'Checking...' : 'Refresh' }}
        </button>
      </div>

      <div class="mt-6 rounded-lg border border-slate-200 bg-slate-50 p-4 text-sm">
        <p v-if="isPending" class="text-slate-600">Checking <code>GET /api/v1/health</code>...</p>

        <div v-else-if="isError" class="space-y-1 text-red-700" role="alert">
          <p class="font-medium">Health check failed</p>
          <p class="text-xs text-red-600">{{ error instanceof Error ? error.message : String(error) }}</p>
        </div>

        <dl v-else-if="data" class="grid grid-cols-2 gap-y-2">
          <dt class="text-slate-500">Status</dt>
          <dd class="font-medium text-emerald-700">{{ data.status }}</dd>

          <dt class="text-slate-500">Service</dt>
          <dd class="font-mono text-slate-800">{{ data.service }}</dd>

          <dt class="text-slate-500">Database</dt>
          <dd class="font-medium text-emerald-700">{{ data.database }}</dd>

          <dt class="text-slate-500">Timestamp</dt>
          <dd class="font-mono text-xs text-slate-700">{{ data.timestamp }}</dd>
        </dl>
      </div>
    </section>
  </main>
</template>
