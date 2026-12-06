import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Сборка кладётся в build/frontend и включается Gradle в JAR (static/).
// В режиме разработки запросы /api проксируются на Spring Boot (порт 8080).
export default defineConfig({
  plugins: [react()],
  base: './',
  build: { outDir: '../build/frontend', emptyOutDir: true },
  server: { proxy: { '/api': 'http://localhost:8080' } },
});
