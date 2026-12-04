import { fileURLToPath, URL } from 'node:url'
import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  // 开发期 /api 代理到网关。本机 8080 常被其他服务占用，网关演示端口为 18080，
  // 因此默认取 18080；可用 VITE_PROXY_TARGET（进程环境或 .env 文件）覆盖。
  const proxyTarget =
    process.env.VITE_PROXY_TARGET || env.VITE_PROXY_TARGET || 'http://127.0.0.1:18080'

  return {
    plugins: [vue()],
    resolve: {
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url))
      }
    },
    server: {
      port: 5173,
      proxy: {
        '/api': {
          target: proxyTarget,
          changeOrigin: true,
          configure: (proxy) => {
            // Node 24 的 http 客户端对「Connection: close 之后还有字节」非常严格，
            // Spring Cloud Gateway 复用连接时会被判成 Parse Error。这里强制每个代理请求
            // 独立连接（Connection: close），避免复用残留字节。
            proxy.on('proxyReq', (proxyReq) => {
              proxyReq.setHeader('Connection', 'close')
            })
          }
        }
      }
    },
    build: {
      outDir: 'dist',
      sourcemap: false
    }
  }
})
