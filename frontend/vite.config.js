import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      util: 'util',
      events: 'events',
      inherits: 'inherits'
    }
  },
  optimizeDeps: {
    include: ['sharedb/lib/client', 'rich-text', 'util', 'events', 'inherits']
  },
  server: {
    port: 5173
  }
})
