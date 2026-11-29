import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

// Фронтенд живёт на 5173, backend — на 8080.
// Прокси /api нужен, чтобы браузер не ругался на CORS во время разработки.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
  build: {
    outDir: 'dist',
    sourcemap: false,
  },
});
