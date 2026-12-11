<script setup lang="ts">
import { computed } from 'vue'
import { LogOut, Settings, ShieldCheck, Users } from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import AnchoredPopover from '@/components/AnchoredPopover.vue'
import { themeOptions } from '@/modules/workbench/navigation'
import { useOwnerSessionStore } from '@/stores/ownerSession'
import { useWorkbenchStore } from '@/stores/workbench'

const session = useOwnerSessionStore()
const store = useWorkbenchStore()
const router = useRouter()

const displayName = computed(() => session.user?.displayName?.trim() || session.user?.email || '个人账户')
const email = computed(() => session.user?.email || '')
const avatarChar = computed(() => displayName.value.slice(0, 1).toUpperCase())

function navigate(path: string, close: () => void) {
  close()
  void router.push(path)
}

async function handleLogout(close: () => void) {
  close()
  await session.logout()
}
</script>

<template>
  <div class="wb-sidebar-footer" aria-label="个人账户与设置">
    <AnchoredPopover
      label="个人账户菜单"
      :width="236"
      role="dialog"
      trigger-class="wb-row min-w-0 flex-1 text-left"
    >
      <template #trigger>
        <span
          class="grid size-6 shrink-0 place-items-center rounded-full bg-[var(--accent-soft)] text-[11px] font-semibold text-[var(--accent)]"
          aria-hidden="true"
        >
          {{ avatarChar }}
        </span>
        <span class="min-w-0 flex-1 truncate text-[13px] font-medium text-[var(--text-primary)]" :title="email || displayName">
          {{ displayName }}
        </span>
        <span
          v-if="session.isAdmin"
          class="shrink-0 rounded bg-[var(--accent-soft)] px-1.5 py-0.5 text-[10px] font-medium text-[var(--accent)]"
        >
          Admin
        </span>
      </template>

      <template #default="{ close }">
        <div class="grid gap-1 p-1">
          <div class="mb-1 border-b border-[var(--border-subtle)] px-2 pb-2 pt-1">
            <div class="flex items-center gap-1.5">
              <span class="truncate text-sm font-semibold text-[var(--text-primary)]">{{ displayName }}</span>
              <span
                v-if="session.isAdmin"
                class="inline-flex shrink-0 items-center rounded bg-[var(--accent-soft)] px-1.5 py-0.5 text-[10px] font-medium text-[var(--accent)]"
              >
                Admin
              </span>
            </div>
            <p v-if="email" class="mt-0.5 truncate text-xs text-[var(--text-secondary)]">{{ email }}</p>
          </div>

          <button type="button" class="wb-row w-full" @click="navigate('/settings/account', close)">
            <ShieldCheck class="size-4 shrink-0" /> 账号与安全
          </button>
          <button
            v-if="session.isAdmin"
            type="button"
            class="wb-row w-full"
            @click="navigate('/settings/admin', close)"
          >
            <Users class="size-4 shrink-0" /> 用户与邀请管理
          </button>
          <button type="button" class="wb-row w-full" @click="navigate('/settings', close)">
            <Settings class="size-4 shrink-0" />
            <span class="flex-1 text-left">设置</span>
            <kbd class="font-mono text-[10px] text-[var(--text-muted)]">⌘,</kbd>
          </button>

          <div class="my-1 grid grid-cols-3 gap-1 px-1" role="group" aria-label="外观主题">
            <button
              v-for="option in themeOptions"
              :key="option.value"
              type="button"
              class="wb-button w-full justify-center"
              :aria-pressed="store.theme === option.value"
              @click="store.setTheme(option.value)"
            >
              {{ option.label }}
            </button>
          </div>

          <div class="mt-0.5 border-t border-[var(--border-subtle)] pt-1">
            <button
              type="button"
              class="wb-row wb-row-danger w-full"
              :disabled="session.locking"
              @click="handleLogout(close)"
            >
              <LogOut class="size-4 shrink-0" />
              {{ session.locking ? '正在退出…' : '退出登录 / 切换账号' }}
            </button>
          </div>
        </div>
      </template>
    </AnchoredPopover>

    <RouterLink
      to="/settings"
      class="wb-icon"
      aria-label="打开设置"
      title="打开设置 (⌘,)"
    >
      <Settings class="size-4" />
    </RouterLink>
  </div>
</template>
