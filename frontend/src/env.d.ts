/// <reference types="vite/client" />

interface ImportMetaEnv {
  /**
   * 后端统一入口（gateway）。开发期由 vite proxy 转发，缺省值见 .env.development。
   * 生产构建必须显式注入，缺失时 src/api/client.ts 会在启动时报错。
   */
  readonly VITE_API_BASE_URL?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}

declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<{}, {}, any>
  export default component
}
