<script setup lang="ts">
import { RouterLink } from 'vue-router'

const links = [
  { to: '/welcome', label: '产品概览' },
  { to: '/docs', label: '开发者文档' },
  { to: '/docs/auth', label: '认证与会话' },
  { to: '/docs/mcp', label: 'MCP 接入' },
  { to: '/docs/api', label: 'OpenAPI 字典' },
  { to: '/docs/self-hosting', label: '私有化部署' },
]
</script>

<template>
  <footer class="portal-footer">
    <div class="portal-layout portal-footer-inner">
      <RouterLink class="portal-footer-wordmark" to="/welcome" aria-label="返回产品介绍">
        los<span>.</span>
      </RouterLink>
      <span>Learning OS V3.3</span>
      <nav class="portal-footer-nav" aria-label="页脚导航">
        <template v-for="link in links" :key="link.to">
          <span class="portal-footer-divider" aria-hidden="true">/</span>
          <RouterLink :to="link.to">{{ link.label }}</RouterLink>
        </template>
      </nav>
      <span class="portal-footer-credit">PERSONAL LEARNING OPERATING SYSTEM · MODULITH + MCP</span>
    </div>
  </footer>
</template>
