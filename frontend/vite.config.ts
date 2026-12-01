import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// SPEC §1.3：前端 5173，/api 全部代理到后端 8080；源码内一律使用 API_BASE='/api'
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  server: {
    port: 5173,
    host: '0.0.0.0',
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true
      }
    }
  },
  build: {
    chunkSizeWarningLimit: 1600,
    rollupOptions: {
      output: {
        manualChunks: {
          // element-plus 深度依赖 vue/dayjs，拆两个 chunk 会产生循环引用告警，合并为一个框架 chunk
          vendor: ['vue', 'vue-router', 'pinia', 'axios', 'dayjs', 'element-plus', '@element-plus/icons-vue'],
          chart: ['echarts']
        }
      }
    }
  }
})
