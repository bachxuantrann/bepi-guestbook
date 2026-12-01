import { fileURLToPath, URL } from 'node:url'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
  },
  // 5174 khớp redirect URI của client guestbook-web và CORS của Guestbook API
  server: { port: 5174, strictPort: true },
  build: {
    rollupOptions: {
      // silent.html: trang trong iframe ẩn để hỏi Keycloak còn session SSO không
      input: {
        main: fileURLToPath(new URL('./index.html', import.meta.url)),
        silent: fileURLToPath(new URL('./silent.html', import.meta.url)),
      },
    },
  },
})
