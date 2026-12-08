import { execFileSync } from 'node:child_process'
import { resolve } from 'node:path'

/**
 * E2E 收尾：把测试导入的 E2E* 企业/批次清掉，避免污染演示看板的数字。
 * 清理失败不阻断测试结果（例如 CI 里没有本地 MySQL 容器）。
 */
export default function globalTeardown(): void {
  const script = resolve(__dirname, '../../scripts/cleanup-e2e.ps1')
  try {
    execFileSync('powershell', ['-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', script], {
      stdio: 'ignore',
      timeout: 60_000
    })
  } catch {
    // 本地没有容器/Docker 未启动时忽略，测试本身仍然有效。
  }
}
