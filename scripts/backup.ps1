# 全量备份四个 schema，保留最近 5 份
# 用法：powershell -ExecutionPolicy Bypass -File scripts\backup.ps1 [-Keep 5]
param(
    [int]$Keep = 5,
    [string]$Container = 'industry-mysql'
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$backupRoot = Join-Path $root 'backups'
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$target = Join-Path $backupRoot $stamp

$dbs = @('system_db', 'data_db', 'ai_db', 'curriculum_db')

$running = (docker inspect -f '{{.State.Running}}' $Container 2>$null)
if ($running -ne 'true') {
    throw "MySQL 容器 '$Container' 未运行，先执行 scripts\start-demo.ps1"
}

New-Item -ItemType Directory -Force -Path $target | Out-Null
Write-Host "备份到 $target"

foreach ($db in $dbs) {
    $remote = "/tmp/$db.sql"
    # 在容器内重定向，避免 PowerShell 管道破坏 UTF-8 中文
    docker exec $Container sh -c "mysqldump -uroot -prootpw --default-character-set=utf8mb4 --single-transaction --routines --triggers --set-gtid-purged=OFF $db > $remote"
    if ($LASTEXITCODE -ne 0) { throw "mysqldump $db 失败" }
    docker cp "${Container}:$remote" (Join-Path $target "$db.sql") | Out-Null
    docker exec $Container sh -c "rm -f $remote"
    $size = (Get-Item (Join-Path $target "$db.sql")).Length
    Write-Host ("  {0,-14} {1,10:N0} 字节" -f $db, $size)
}

$manifest = [ordered]@{
    createdAt = (Get-Date).ToString('o')
    container = $Container
    databases = $dbs
    files     = @{}
}
foreach ($db in $dbs) {
    $manifest.files[$db] = (Get-Item (Join-Path $target "$db.sql")).Length
}
$manifest | ConvertTo-Json -Depth 3 | Set-Content -Encoding UTF8 (Join-Path $target 'manifest.json')

# 只保留最近 N 份
$all = Get-ChildItem $backupRoot -Directory | Sort-Object Name -Descending
if ($all.Count -gt $Keep) {
    $all | Select-Object -Skip $Keep | ForEach-Object {
        Remove-Item $_.FullName -Recurse -Force
        Write-Host "清理旧备份 $($_.Name)"
    }
}

Write-Host "完成：$target"
