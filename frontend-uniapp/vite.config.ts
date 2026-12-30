import { defineConfig } from 'vite'
import uni from '@dcloudio/vite-plugin-uni'

export default defineConfig({
  base: '/app/',
  plugins: [uni()],
  server: {
    port: 5173,
    host: '127.0.0.1'
  }
})
