<script setup lang="ts">
import { computed, watch } from 'vue'
import { ArrowRight, Moon, Sun } from 'lucide-vue-next'
import { RouterLink, useRoute } from 'vue-router'
import { useOwnerSessionStore } from '@/stores/ownerSession'
import { useHeaderLight } from '../composables/useHeaderLight'
import { usePortalLocale } from '../composables/usePortalLocale'
import { usePortalTheme } from '../composables/usePortalTheme'
import { useScrollHeader } from '../composables/useScrollHeader'

const props = withDefaults(
  defineProps<{
    subtitle?: string
    scrolledSubtitle?: string
    navLinks?: Array<{ label: string; to?: string; href?: string; active?: boolean }>
  }>(),
  {
    subtitle: 'LEARNING OS · V3.7',
    scrolledSubtitle: 'KNOWLEDGE & EXECUTION',
  },
)

const route = useRoute()
const session = useOwnerSessionStore()
const { isEn, toggleLocale } = usePortalLocale()
const { dark, toggleTheme } = usePortalTheme()
const { scrolled, inSections, progress, schedule } = useScrollHeader()
const { track, beam, startupBeam, starting, active, handingOff, finishSweep } = useHeaderLight()

const isUnlocked = computed(() => session.phase === 'unlocked')
const identity = computed(() => (inSections.value ? props.scrolledSubtitle : props.subtitle))

const resolvedNavLinks = computed(() => {
  if (props.navLinks) return props.navLinks
  return isEn.value
    ? [
        { label: 'Overview', to: '/welcome' },
        { label: 'Docs', to: '/docs' },
        { label: 'MCP', to: '/docs/mcp' },
        { label: 'OpenAPI', to: '/docs/api' },
      ]
    : [
        { label: '概览', to: '/welcome' },
        { label: '开发者文档', to: '/docs' },
        { label: 'MCP 接入', to: '/docs/mcp' },
        { label: 'OpenAPI', to: '/docs/api' },
      ]
})

const themeToggleLabel = computed(() => {
  if (isEn.value) {
    return dark.value ? 'Switch to light theme' : 'Switch to dark theme'
  }
  return dark.value ? '切换为浅色主题' : '切换为深色主题'
})

const localeToggleLabel = computed(() =>
  isEn.value ? '切换为中文' : 'Switch to English',
)

watch(() => route.fullPath, schedule, { flush: 'post' })
</script>

<template>
  <div class="portal-topbar-space" aria-hidden="true" />
  <header class="portal-topbar" :class="{ 'is-scrolled': scrolled }">
    <RouterLink class="portal-brand" to="/welcome">
      <span class="portal-brand-mark" aria-hidden="true">los<span>.</span></span>
      <span class="portal-brand-identity">
        <span class="portal-brand-name">Learning OS</span>
        <span class="portal-brand-sub">
          <Transition name="header-identity" mode="out-in">
            <span :key="identity">{{ identity }}</span>
          </Transition>
        </span>
      </span>
    </RouterLink>

    <div class="portal-center-slot">
      <slot name="center">
        <nav class="portal-toolbar portal-main-nav" :aria-label="isEn ? 'Primary navigation' : '主导航'">
          <template v-for="item in resolvedNavLinks" :key="item.label">
            <RouterLink
              v-if="item.to"
              :to="item.to"
              :class="{ 'is-current': item.active ?? route.path === item.to }"
            >
              {{ item.label }}
            </RouterLink>
            <a v-else-if="item.href" :href="item.href">{{ item.label }}</a>
          </template>
        </nav>
      </slot>
    </div>

    <div class="portal-toolbar portal-header-actions">
      <span class="portal-toolbar-divider" aria-hidden="true" />
      <button
        type="button"
        class="portal-locale-btn"
        data-testid="portal-locale-toggle"
        :aria-label="localeToggleLabel"
        :title="localeToggleLabel"
        @click="toggleLocale"
      >
        <span :class="{ 'is-active': !isEn }">中</span>
        <span class="portal-locale-sep" aria-hidden="true">/</span>
        <span :class="{ 'is-active': isEn }">EN</span>
      </button>

      <button
        type="button"
        class="portal-icon-btn"
        :aria-label="themeToggleLabel"
        :title="themeToggleLabel"
        @click="toggleTheme"
      >
        <Transition name="spin" mode="out-in">
          <Sun v-if="dark" key="sun" class="size-4" />
          <Moon v-else key="moon" class="size-4" />
        </Transition>
      </button>

      <RouterLink v-if="isUnlocked" to="/" class="portal-btn-primary">
        {{ isEn ? 'Open Workspace' : '进入工作台' }} <ArrowRight class="size-3.5" />
      </RouterLink>
      <template v-else>
        <RouterLink to="/login" class="portal-btn-ghost">
          {{ isEn ? 'Sign in' : '登录' }}
        </RouterLink>
        <RouterLink to="/register" class="portal-btn-primary">
          {{ isEn ? 'Join with Invite' : '凭邀请码注册' }}
        </RouterLink>
      </template>
    </div>

    <div
      ref="track"
      class="header-track"
      :class="{
        'is-active': active,
        'is-starting': starting,
        'is-handoff': handingOff,
      }"
      :style="{ '--scroll-progress': progress }"
      aria-hidden="true"
    >
      <div ref="beam" class="header-glow" />
      <div
        v-if="starting"
        ref="startupBeam"
        class="startup-glow"
        @animationend="finishSweep"
      />
    </div>
  </header>
</template>

<style scoped>
.portal-center-slot {
  display: flex;
  align-items: center;
  justify-content: center;
  min-width: 0;
}
</style>
