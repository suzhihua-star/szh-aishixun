# 清理浏览器 E2E 产生的演示数据（企业名 E2E* / 批次文件名 e2e-*）。
# 只用于本地演示库；失败不阻断（E2E teardown 里调用）。
$ErrorActionPreference = 'Continue'
$root = Split-Path -Parent $PSScriptRoot
$sql = Join-Path $root 'scripts\cleanup-e2e.sql'

docker cp $sql industry-mysql:/tmp/cleanup-e2e.sql 2>$null | Out-Null
docker exec industry-mysql sh -c "mysql -uroot -prootpw --default-character-set=utf8mb4 < /tmp/cleanup-e2e.sql" 2>$null | Out-Null
Write-Host 'E2E 数据已清理（如容器不可用会静默跳过）'
