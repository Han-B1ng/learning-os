import { fileURLToPath, URL } from 'node:url'
import tailwindcss from '@tailwindcss/vite'
import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [vue(), tailwindcss()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  build: {
    rollupOptions: {
      output: {
        manualChunks(id) {
          if (!id.includes('node_modules')) return
          if (id.includes('@antv/g6')) return 'antv-g6'
          if (id.includes('@antv/layout') || id.includes('@antv/algorithm') || id.includes('@antv/hierarchy')) {
            return 'antv-layout'
          }
          if (id.includes('@antv/util')) return 'antv-util'
          if (id.includes('@antv/g-') || id.includes('@antv/g/')) return 'antv-g'
          if (id.includes('@antv/')) return 'antv-ui'
          if (id.includes('d3-')) return 'vendor-d3'
          if (id.includes('lucide-vue-next')) return 'vendor-icons'
          if (id.includes('@tanstack/vue-query') || id.includes('axios')) return 'vendor-data'
          if (id.includes('vue') || id.includes('pinia')) return 'vendor-vue'
        },
      },
    },
  },
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: process.env.VITE_API_PROXY_TARGET || 'http://localhost:8080',
        changeOrigin: true,
      },
      '/mcp': {
        target: process.env.VITE_API_PROXY_TARGET || 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
})
