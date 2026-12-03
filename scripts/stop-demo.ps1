# 停止由 start-demo.ps1 启动的进程（不动 MySQL 容器，除非显式 -StopMysql）。
[CmdletBinding()]
param([switch]$StopMysql)

$root = Split-Path -Parent $PSScriptRoot
$pidFile = Join-Path $root 'logs\demo-pids.json'

if (Test-Path $pidFile) {
  $entries = Get-Content $pidFile -Raw | ConvertFrom-Json
  foreach ($entry in @($entries)) {
    if ($entry.pid) {
      try {
        & taskkill.exe /PID $entry.pid /T /F *> $null
        Write-Host "已停止 $($entry.name)（pid=$($entry.pid)）"
      } catch {
        Write-Host "跳过 $($entry.name)（pid=$($entry.pid)）：进程可能已退出"
      }
    }
  }
  Remove-Item $pidFile -Force
} else {
  Write-Host '没有找到 logs/demo-pids.json，尝试按端口结束 Java 进程'
  Get-CimInstance Win32_Process -Filter "Name = 'java.exe'" |
    Where-Object { $_.CommandLine -match 'system-service|data-service|ai-service|curriculum-service|gateway' } |
    ForEach-Object { & taskkill.exe /PID $_.ProcessId /T /F *> $null; Write-Host "已停止 java.exe（pid=$($_.ProcessId)）" }
}

if ($StopMysql) {
  docker stop industry-mysql | Out-Null
  Write-Host '已停止 MySQL 容器 industry-mysql'
}
