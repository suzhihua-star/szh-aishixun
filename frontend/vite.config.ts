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
            // Node 24 的 http 客户端对 `Connection: close` 之后跟随数据体非常严格，
            // Spring Cloud Gateway 复用该连接时浏览器/代理会报 500。去掉该头并保持长连接。
            proxy.on('proxyReq', (proxyReq) => {
              proxyReq.setHeader('Connection', 'keep-alive')
            })
            proxy.on('proxyRes', (proxyRes) => {
              delete proxyRes.headers.connection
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
