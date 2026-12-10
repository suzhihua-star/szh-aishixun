# 本地一键启动：MySQL（3307）→ 4 个业务服务 + 网关（18080）→ 前端（5173）。
# 用法：powershell -ExecutionPolicy Bypass -File scripts\start-demo.ps1
#       ... -SkipBuild      已打包过，跳过 Maven
#       ... -ResetDb        清空并重建四个库（演示数据会丢）
[CmdletBinding()]
param(
  [int]$GatewayPort = 18080,
  [switch]$SkipBuild,
  [switch]$ResetDb,
  [switch]$NoBrowser,
  [switch]$Nacos
)

$ErrorActionPreference = 'Continue'
$root = Split-Path -Parent $PSScriptRoot
$backend = Join-Path $root 'backend'
$frontend = Join-Path $root 'frontend'
$logs = Join-Path $root 'logs'
$jre = 'C:\Program Files (x86)\Eclipse Adoptium\jre-8.0.472.8-hotspot\bin\java.exe'
$mvn = 'C:\Users\suzhihua1\tools\apache-maven-3.9.9\bin\mvn.cmd'
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.12.1'
$jwtSecret = 'industry-platform-local-dev-secret-2026'

# 本机密钥：优先读仓库根目录 .env.ai.local（已 gitignore），不写进仓库、不进提交。
$aiEnvFile = Join-Path $root '.env.ai.local'
if (Test-Path $aiEnvFile) {
  Get-Content $aiEnvFile -Encoding UTF8 | ForEach-Object {
    $line = $_.Trim()
    if ($line -and -not $line.StartsWith('#')) {
      $idx = $line.IndexOf('=')
      if ($idx -gt 0) {
        $name = $line.Substring(0, $idx).Trim()
        $value = $line.Substring($idx + 1).Trim()
        if (-not [Environment]::GetEnvironmentVariable($name)) {
          Set-Item -Path ("Env:" + $name) -Value $value
        }
      }
    }
  }
}

# AI：只有设置了 MIMO_API_KEY 才切到真实模型；未设置时 ai-service 用 stub（不联网）。
if ($env:MIMO_API_KEY) {
  $env:AI_PROVIDER = 'mimo'
  if (-not $env:MIMO_MODEL) { $env:MIMO_MODEL = 'mimo-v2.6-flash' }
} else {
  $env:AI_PROVIDER = 'stub'
}

if (-not (Test-Path $logs)) { New-Item -ItemType Directory -Path $logs | Out-Null }
Set-Location $root

Write-Host '[1/6] 启动 MySQL 容器 industry-mysql（端口 3307）...'
docker start industry-mysql 2>&1 | Out-Null
$mysqlReady = $false
for ($i = 0; $i -lt 30; $i++) {
  docker exec industry-mysql sh -c 'mysqladmin -uroot -prootpw ping --silent' 2>&1 | Out-Null
  if ($LASTEXITCODE -eq 0) { $mysqlReady = $true; break }
  Start-Sleep -Seconds 2
}
if (-not $mysqlReady) { throw 'MySQL 容器未就绪，请确认 Docker Desktop 已启动' }

if ($Nacos) {
  Write-Host '      启动 Nacos（deploy/docker-compose.nacos.yml，8848/9848）...'
  docker-compose -f (Join-Path $root 'deploy\docker-compose.nacos.yml') up -d 2>&1 | Select-Object -Last 3
  $nacosReady = $false
  for ($i = 0; $i -lt 60; $i++) {
    try {
      $probe = Invoke-WebRequest -Uri 'http://127.0.0.1:8848/nacos/v1/console/health/readiness' -UseBasicParsing -TimeoutSec 2
      if ($probe.StatusCode -eq 200) { $nacosReady = $true; break }
    } catch {
      Start-Sleep -Seconds 2
    }
  }
  if (-not $nacosReady) { throw 'Nacos 未就绪，请查看 docker logs njuit-nacos' }
  $env:NACOS_ENABLED = 'true'
  $env:NACOS_ADDR = '127.0.0.1:8848'
  $env:NACOS_GROUP = 'NJUIT_INDUSTRY'
  $env:NACOS_USERNAME = 'nacos'
  $env:NACOS_PASSWORD = 'nacos'
  $env:NACOS_AUTH_ENABLE = 'true'
  Write-Host '      Nacos 就绪（group=NJUIT_INDUSTRY）'
}

if ($ResetDb) {
  Write-Host '      清空并重建四个库（-ResetDb）...'
  docker cp (Join-Path $PSScriptRoot 'reset-db.sql') industry-mysql:/tmp/reset-db.sql 2>&1 | Out-Null
  docker exec industry-mysql sh -c 'mysql -uroot -prootpw --default-character-set=utf8mb4 < /tmp/reset-db.sql' 2>&1 | Out-Null
  if ($LASTEXITCODE -ne 0) { throw '重建数据库失败' }
}

if (-not $SkipBuild) {
  Write-Host '[2/6] 打包后端（首次约 1-2 分钟）...'
  & $mvn -q -DskipTests -f (Join-Path $backend 'pom.xml') package 2>&1 | Select-Object -Last 5
  if ($LASTEXITCODE -ne 0) { throw '后端打包失败，请查看上面的 Maven 输出' }
} else {
  Write-Host '[2/6] 跳过打包'
}

Write-Host '[3/6] 启动服务...'
$mysqlQuery = '?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true'
# 各服务的数据库口令默认值不一致（data-service 默认 root，其余 rootpw），统一注入。
$env:SYSTEM_DB_PASSWORD = 'rootpw'
$env:DATA_DB_PASSWORD = 'rootpw'
$env:AI_DB_PASSWORD = 'rootpw'
$env:CURRICULUM_DB_PASSWORD = 'rootpw'
$services = @(
  @{ name = 'system-service';     port = 8081; env = 'SYSTEM_DB_URL';     db = 'system_db' },
  @{ name = 'data-service';       port = 8082; env = 'DATA_DB_URL';       db = 'data_db' },
  @{ name = 'ai-service';         port = 8083; env = 'AI_DB_URL';         db = 'ai_db' },
  @{ name = 'curriculum-service'; port = 8084; env = 'CURRICULUM_DB_URL'; db = 'curriculum_db' }
)
$tracked = @()
foreach ($svc in $services) {
  $jar = Join-Path $backend "$($svc.name)\target\$($svc.name)-0.1.0-SNAPSHOT.jar"
  if (-not (Test-Path $jar)) { throw "缺少打包产物：$jar（先执行不带 -SkipBuild 的启动）" }
  Set-Item -Path "env:$($svc.env)" -Value "jdbc:mysql://localhost:3307/$($svc.db)$mysqlQuery"
  $env:JWT_SECRET = $jwtSecret
  $proc = Start-Process -FilePath $jre -ArgumentList @('-jar', $jar) -WorkingDirectory (Join-Path $backend $svc.name) `
      -RedirectStandardOutput (Join-Path $logs "$($svc.name).out.log") `
      -RedirectStandardError (Join-Path $logs "$($svc.name).err.log") -WindowStyle Hidden -PassThru
  $tracked += New-Object PSObject -Property @{ name = $svc.name; pid = $proc.Id; port = $svc.port }
  Write-Host "      $($svc.name) 启动中（pid=$($proc.Id)）"
}

$gatewayJar = Join-Path $backend 'gateway\target\gateway-0.1.0-SNAPSHOT.jar'
$env:SERVER_PORT = "$GatewayPort"
$env:JWT_SECRET = $jwtSecret
if ($Nacos) { $env:SPRING_PROFILES_ACTIVE = 'nacos' }
$gateway = Start-Process -FilePath $jre -ArgumentList @('-jar', $gatewayJar) -WorkingDirectory (Join-Path $backend 'gateway') `
    -RedirectStandardOutput (Join-Path $logs 'gateway.out.log') `
    -RedirectStandardError (Join-Path $logs 'gateway.err.log') -WindowStyle Hidden -PassThru
$tracked += New-Object PSObject -Property @{ name = 'gateway'; pid = $gateway.Id; port = $GatewayPort }
Write-Host "      gateway 启动中（pid=$($gateway.Id)，端口 $GatewayPort）"
$tracked | ConvertTo-Json | Set-Content -Path (Join-Path $logs 'demo-pids.json') -Encoding UTF8

Write-Host '[4/6] 等待服务健康（Flyway 会在启动时建表）...'
$ports = @(8081, 8082, 8083, 8084, $GatewayPort)
$allUp = $true
foreach ($p in $ports) {
  $up = $false
  for ($i = 0; $i -lt 90; $i++) {
    try {
      $response = Invoke-WebRequest -Uri "http://localhost:$p/actuator/health" -UseBasicParsing -TimeoutSec 2
      if ($response.StatusCode -eq 200) { $up = $true; break }
    } catch {
      Start-Sleep -Seconds 2
    }
  }
  if ($up) { Write-Host "      端口 $p 健康检查通过" } else { $allUp = $false; Write-Host "      端口 $p 未就绪，查看 logs/ 下日志" }
}
if (-not $allUp) { Write-Host '      有服务未就绪，先修日志再继续；演示账号仍会尝试写入。' }

Write-Host '[5/6] 写入演示账号与演示数据源（幂等）...'
docker cp (Join-Path $PSScriptRoot 'seed-system.sql') industry-mysql:/tmp/seed-system.sql 2>&1 | Out-Null
$seed = & docker exec industry-mysql sh -c 'mysql -uroot -prootpw --default-character-set=utf8mb4 system_db < /tmp/seed-system.sql' 2>&1
if ($LASTEXITCODE -ne 0) { Write-Host $seed; Write-Host '      演示账号写入失败（多半是服务尚未建表）' }
docker cp (Join-Path $PSScriptRoot 'seed-data.sql') industry-mysql:/tmp/seed-data.sql 2>&1 | Out-Null
$seedData = & docker exec industry-mysql sh -c 'mysql -uroot -prootpw --default-character-set=utf8mb4 data_db < /tmp/seed-data.sql' 2>&1
docker cp (Join-Path $PSScriptRoot 'fix-encoding.sql') industry-mysql:/tmp/fix-encoding.sql 2>&1 | Out-Null
& docker exec industry-mysql sh -c 'mysql -uroot -prootpw --default-character-set=utf8mb4 < /tmp/fix-encoding.sql' 2>&1 | Out-Null
docker cp (Join-Path $PSScriptRoot 'grant-roles.sql') industry-mysql:/tmp/grant-roles.sql 2>&1 | Out-Null
& docker exec industry-mysql sh -c 'mysql -uroot -prootpw --default-character-set=utf8mb4 system_db < /tmp/grant-roles.sql' 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) { Write-Host $seedData; Write-Host '      演示数据源写入失败' }

Write-Host '[6/6] 启动前端开发服务器（5173）...'
$env:VITE_PROXY_TARGET = "http://localhost:$GatewayPort"
$pnpm = (Get-Command pnpm.cmd -ErrorAction SilentlyContinue).Source
if (-not $pnpm) { throw '未找到 pnpm.cmd，请先在 frontend 目录执行 pnpm install' }
$web = Start-Process -FilePath 'cmd.exe' `
    -ArgumentList '/c', "set VITE_PROXY_TARGET=http://localhost:$GatewayPort&& pnpm dev --host 127.0.0.1" `
    -WorkingDirectory $frontend `
    -RedirectStandardOutput (Join-Path $logs 'frontend.out.log') `
    -RedirectStandardError (Join-Path $logs 'frontend.err.log') -WindowStyle Hidden -PassThru
Write-Host "      frontend 启动中（pid=$($web.Id)）"

Start-Sleep -Seconds 6
Write-Host ''
Write-Host '================ 启动完成 ================'
Write-Host "前端：   http://127.0.0.1:5173"
Write-Host "网关：   http://localhost:$GatewayPort/actuator/health"
if ($Nacos) { Write-Host "Nacos：  http://127.0.0.1:8848/nacos（standalone，鉴权 nacos/nacos，group=NJUIT_INDUSTRY）" }
Write-Host '账号：   admin/admin123（系统管理员）、auditor/audit123（审计员）'
Write-Host '         teacher/teach123（教师）、analyst/analyst123（数据分析员）'
Write-Host '日志：   logs/*.out.log 与 logs/*.err.log'
Write-Host '停止：   powershell -ExecutionPolicy Bypass -File scripts\stop-demo.ps1'
Write-Host '=========================================='
if (-not $NoBrowser) { Start-Process 'http://127.0.0.1:5173' }
