import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// 백엔드(Spring Boot, 8080)로 /api 프록시. 앱 코드는 상대 경로만 쓴다.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    // 로컬 확인용 터널(trycloudflare) 등 외부 호스트에서의 dev 서버 접근 허용
    allowedHosts: true,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
})
