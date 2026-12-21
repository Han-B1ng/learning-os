<script setup lang="ts">
import { computed } from 'vue'
import { BookOpen, CircleHelp, Compass, LogOut, Palette, Send, Settings, UserRound, Zap } from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import AnchoredPopover from '@/components/AnchoredPopover.vue'
import { useOwnerSessionStore } from '@/stores/ownerSession'

const session = useOwnerSessionStore()
const router = useRouter()

const displayName = computed(() => session.user?.displayName?.trim() || session.user?.email || '个人账户')
const email = computed(() => session.user?.email || '')
const roleLabel = computed(() => (session.isAdmin ? 'Admin' : 'Member'))
const subtitle = computed(() => (email.value ? `${roleLabel.value} · ${email.value}` : roleLabel.value))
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
  <div class="wb-sidebar-footer" aria-label="个人账户菜单栏">
    <AnchoredPopover
      label="个人账户菜单"
      :width="268"
      :max-height="400"
      role="dialog"
      trigger-class="wb-row w-full py-1.5 text-left aria-expanded:bg-[var(--bg-surface-active)]"
    >
      <template #trigger>
        <span
          class="grid size-6 shrink-0 place-items-center rounded-full border border-[var(--border-strong)] bg-[var(--bg-surface-active)] font-mono text-[11px] font-semibold text-[var(--text-primary)]"
          style="box-shadow: inset 0 1px 0 var(--rim-light)"
          aria-hidden="true"
        >
          {{ avatarChar }}
        </span>
        <span class="min-w-0 flex-1 truncate text-[13px] font-medium text-[var(--text-primary)]" :title="email || displayName">
          {{ displayName }}
        </span>
      </template>

      <template #default="{ close }">
        <div class="flex min-w-0 flex-col gap-0.5 p-1">
          <div class="mb-1 flex min-w-0 items-center gap-2.5 border-b border-[var(--border-subtle)] px-2 pb-2.5 pt-1">
            <span
              class="grid size-8 shrink-0 place-items-center rounded-full border border-[var(--border-strong)] bg-[var(--bg-surface-active)] font-mono text-xs font-semibold text-[var(--text-primary)]"
              style="box-shadow: inset 0 1px 0 var(--rim-light)"
              aria-hidden="true"
            >
              {{ avatarChar }}
            </span>
            <div class="min-w-0 flex-1 overflow-hidden">
              <div class="truncate text-[13.5px] font-semibold leading-tight text-[var(--text-primary)]">
                {{ displayName }}
              </div>
              <p class="mt-0.5 truncate text-xs text-[var(--text-muted)]" :title="subtitle">
                {{ subtitle }}
              </p>
            </div>
          </div>

          <button
            v-if="session.isAdmin"
            type="button"
            class="wb-row min-h-8 w-full"
            @click="navigate('/settings/admin', close)"
          >
            <Send class="size-4 shrink-0" />
            <span class="min-w-0 flex-1 truncate text-left">邀请与用户管理</span>
          </button>
          <button type="button" class="wb-row min-h-8 w-full" @click="navigate('/settings/appearance', close)">
            <Palette class="size-4 shrink-0" />
            <span class="min-w-0 flex-1 truncate text-left">外观与主题</span>
          </button>
          <button type="button" class="wb-row min-h-8 w-full" @click="navigate('/settings/account', close)">
            <UserRound class="size-4 shrink-0" />
            <span class="min-w-0 flex-1 truncate text-left">个人资料与安全</span>
          </button>
          <button type="button" class="wb-row min-h-8 w-full" @click="navigate('/settings/ai-connections', close)">
            <Zap class="size-4 shrink-0" />
            <span class="min-w-0 flex-1 truncate text-left">AI 连接与 MCP</span>
          </button>
          <button type="button" class="wb-row min-h-8 w-full" @click="navigate('/settings', close)">
            <Settings class="size-4 shrink-0" />
            <span class="min-w-0 flex-1 truncate text-left">设置</span>
            <kbd class="shrink-0 font-mono text-[11px] text-[var(--text-muted)]">⌘,</kbd>
          </button>

          <div class="mt-1 border-t border-[var(--border-subtle)] pt-1">
            <button type="button" class="wb-row min-h-8 w-full" @click="navigate('/welcome', close)">
              <Compass class="size-4 shrink-0" />
              <span class="min-w-0 flex-1 truncate text-left">产品概览</span>
            </button>
            <button type="button" class="wb-row min-h-8 w-full" @click="navigate('/docs', close)">
              <BookOpen class="size-4 shrink-0" />
              <span class="min-w-0 flex-1 truncate text-left">开发者文档</span>
            </button>
            <button type="button" class="wb-row min-h-8 w-full" @click="navigate('/settings/about', close)">
              <CircleHelp class="size-4 shrink-0" />
              <span class="min-w-0 flex-1 truncate text-left">快捷键与状态</span>
            </button>
            <button
              type="button"
              class="wb-row wb-row-danger min-h-8 w-full"
              :disabled="session.locking"
              @click="handleLogout(close)"
            >
              <LogOut class="size-4 shrink-0" />
              <span class="min-w-0 flex-1 truncate text-left">{{ session.locking ? '正在退出…' : '退出登录' }}</span>
            </button>
          </div>
        </div>
      </template>
    </AnchoredPopover>
  </div>
</template>
