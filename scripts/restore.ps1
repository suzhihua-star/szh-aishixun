# 从 backups/<时间戳>/ 恢复四个 schema
# 用法：powershell -ExecutionPolicy Bypass -File scripts\restore.ps1 -Path backups\20261204-201500 [-Yes]
param(
    [Parameter(Mandatory = $true)][string]$Path,
    [string]$Container = 'industry-mysql',
    [switch]$Yes
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
if (-not [System.IO.Path]::IsPathRooted($Path)) { $Path = Join-Path $root $Path }
if (-not (Test-Path $Path)) { throw "备份目录不存在：$Path" }

$dbs = @('system_db', 'data_db', 'ai_db', 'curriculum_db')
foreach ($db in $dbs) {
    if (-not (Test-Path (Join-Path $Path "$db.sql"))) { throw "缺少 $db.sql" }
}

$running = (docker inspect -f '{{.State.Running}}' $Container 2>$null)
if ($running -ne 'true') { throw "MySQL 容器 '$Container' 未运行" }

if (-not $Yes) {
    Write-Host "即将用 $Path 覆盖以下库：$($dbs -join ', ')" -ForegroundColor Yellow
    $answer = Read-Host "输入 YES 继续"
    if ($answer -ne 'YES') { Write-Host '已取消'; exit 1 }
}

Write-Host '停止应用服务（避免恢复期间继续写入）'
& (Join-Path $PSScriptRoot 'stop-demo.ps1') | Out-Null

foreach ($db in $dbs) {
    $local = Join-Path $Path "$db.sql"
    $remote = "/tmp/restore-$db.sql"
    docker cp $local "${Container}:$remote" | Out-Null
    docker exec $Container sh -c "mysql -uroot -prootpw --default-character-set=utf8mb4 -e 'DROP DATABASE IF EXISTS $db; CREATE DATABASE $db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;'"
    docker exec $Container sh -c "mysql -uroot -prootpw --default-character-set=utf8mb4 $db < $remote"
    if ($LASTEXITCODE -ne 0) { throw "恢复 $db 失败" }
    docker exec $Container sh -c "rm -f $remote"
    Write-Host "  已恢复 $db"
}

Write-Host '恢复完成。执行 scripts\start-demo.ps1 重新启动服务。' -ForegroundColor Green
