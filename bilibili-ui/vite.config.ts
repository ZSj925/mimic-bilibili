import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), 'BACKEND_')
  const proxy = {
    '/api/': {
      target: env.BACKEND_URL || 'http://127.0.0.1:8080',
      changeOrigin: true,
      rewrite: (path: string) => path.slice(4),
    },
  }
  return { plugins: [vue()], server: { proxy }, preview: { proxy } }
})
