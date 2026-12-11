#requires -Version 5.1
<#
.SYNOPSIS
    将 docs/cases 下的教学案例上传到 curriculum-service 的案例资源库（幂等）。

.DESCRIPTION
    每个案例以 Markdown 文件上传，绑定课程知识点。服务端按 resourceCode + 文件内容摘要判重：
    内容未变时返回既有资源；内容变化时生成新版本（versionNo + 1），旧文件保留。

.PARAMETER BaseUrl
    curriculum-service 地址，默认 http://127.0.0.1:8084（直连），也可传网关 http://127.0.0.1:18080。

.PARAMETER UploaderId
    上传人用户 id，默认 3（种子数据中的 teacher 张老师）。

.PARAMETER DryRun
    只打印将上传的案例与绑定关系，不发起请求。

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts/seed-cases.ps1 -DryRun
    powershell -ExecutionPolicy Bypass -File scripts/seed-cases.ps1
#>
[CmdletBinding()]
param(
    [string]$BaseUrl = 'http://127.0.0.1:8084',
    [long]$UploaderId = 3,
    [switch]$DryRun
)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$repoRoot = Split-Path -Parent $PSScriptRoot
$casesDir = Join-Path $repoRoot 'docs\cases'
if (-not (Test-Path -LiteralPath $casesDir)) {
    throw "案例目录不存在：$casesDir"
}

# 案例 → 知识点映射（knowledge_point.id 见 scripts/seed-curriculum.sql）
$catalog = @(
    [pscustomobject]@{
        Code = 'CASE-DATA-001'
        File = 'CASE-DATA-001-招聘数据清洗与归一.md'
        Type = 'CASE'
        KpIds = @(1, 2)
        Description = '薪资/学历/经验归一，隔离与来源追溯（KP-01、KP-02）'
    }
    [pscustomobject]@{
        Code = 'CASE-SQL-002'
        File = 'CASE-SQL-002-技能需求统计与索引调优.md'
        Type = 'CASE'
        KpIds = @(3, 4)
        Description = 'Top-N 统计口径与执行计划调优（KP-03、KP-04）'
    }
    [pscustomobject]@{
        Code = 'CASE-TX-003'
        File = 'CASE-TX-003-批次导入幂等与事务边界.md'
        Type = 'PROJECT'
        KpIds = @(3, 5)
        Description = '批次导入幂等、事务边界与覆盖复核（KP-03、KP-05）'
    }
    [pscustomobject]@{
        Code = 'CASE-TEST-004'
        File = 'CASE-TEST-004-幂等与并发导入测试设计.md'
        Type = 'LAB'
        KpIds = @(5, 6)
        Description = '幂等/并发/覆盖复核的集成测试矩阵（KP-05、KP-06）'
    }
    [pscustomobject]@{
        Code = 'CASE-AI-005'
        File = 'CASE-AI-005-AI抽取分级复核与审计.md'
        Type = 'PROJECT'
        KpIds = @(2, 6)
        Description = 'AI 抽取分级生效、人工复核与审计留痕（KP-02、KP-06）'
    }
)

function Get-CaseTitle {
    param([string]$Text, [string]$Fallback)
    foreach ($line in ($Text -split "`r?`n")) {
        if ($line -match '^#\s+(.+?)\s*$') {
            return $Matches[1].Trim()
        }
    }
    return $Fallback
}

# 预检：文件存在性、编码可读性
$planned = foreach ($item in $catalog) {
    $path = Join-Path $casesDir $item.File
    if (-not (Test-Path -LiteralPath $path)) {
        throw "缺少案例文件：$path"
    }
    $text = Get-Content -LiteralPath $path -Raw -Encoding UTF8
    if ([string]::IsNullOrWhiteSpace($text)) {
        throw "案例文件为空：$path"
    }
    [pscustomobject]@{
        Code = $item.Code
        Path = $path
        FileName = $item.File
        Title = Get-CaseTitle -Text $text -Fallback $item.Code
        Type = $item.Type
        KpIds = $item.KpIds
        Description = $item.Description
        Bytes = [System.Text.Encoding]::UTF8.GetByteCount($text)
    }
}

Write-Host "案例目录：$casesDir"
Write-Host ("计划上传 {0} 个案例，上传人 id={1}" -f $planned.Count, $UploaderId)
Write-Host ''

if ($DryRun) {
    $planned |
        Select-Object Code, Type, Title, @{ Name = 'KpIds'; Expression = { $_.KpIds -join ',' } }, @{ Name = 'KB'; Expression = { [math]::Round($_.Bytes / 1KB, 1) } } |
        Format-Table -AutoSize |
        Out-String |
        Write-Host
    Write-Host 'DryRun：未发起任何请求。'
    return
}

# 直连 8084；若走网关，需网关已放行 /api/v1/cases
$endpoint = ($BaseUrl.TrimEnd('/')) + '/api/v1/cases'

try {
    Add-Type -AssemblyName System.Net.Http -ErrorAction Stop
} catch {
    # PowerShell 7 默认已加载，忽略
}

$client = New-Object System.Net.Http.HttpClient
$client.Timeout = [TimeSpan]::FromSeconds(60)
$client.DefaultRequestHeaders.Add('X-User-Id', "$UploaderId")

$results = @()
try {
    foreach ($item in $planned) {
        Write-Host ("→ [{0}] {1}" -f $item.Code, $item.Title)

        $form = New-Object System.Net.Http.MultipartFormDataContent
        try {
            $text = Get-Content -LiteralPath $item.Path -Raw -Encoding UTF8
            $bytes = [System.Text.Encoding]::UTF8.GetBytes($text)
            $fileContent = New-Object System.Net.Http.ByteArrayContent (, $bytes)
            $fileContent.Headers.ContentType = [System.Net.Http.Headers.MediaTypeHeaderValue]::Parse('text/markdown; charset=utf-8')
            # 文件名使用资源编码，避免中文文件名的 multipart 编码差异
            $form.Add($fileContent, 'file', ($item.Code + '.md'))

            $form.Add((New-Object System.Net.Http.StringContent($item.Code, [System.Text.Encoding]::UTF8)), 'resourceCode')
            $form.Add((New-Object System.Net.Http.StringContent($item.Title, [System.Text.Encoding]::UTF8)), 'title')
            $form.Add((New-Object System.Net.Http.StringContent($item.Type, [System.Text.Encoding]::UTF8)), 'resourceType')
            $form.Add((New-Object System.Net.Http.StringContent($item.Description, [System.Text.Encoding]::UTF8)), 'description')
            foreach ($kpId in $item.KpIds) {
                $form.Add((New-Object System.Net.Http.StringContent([string]$kpId, [System.Text.Encoding]::UTF8)), 'kpIds')
            }

            $response = $client.PostAsync($endpoint, $form).GetAwaiter().GetResult()
            $body = $response.Content.ReadAsStringAsync().GetAwaiter().GetResult()

            if (-not $response.IsSuccessStatusCode) {
                throw ("HTTP {0}：{1}" -f [int]$response.StatusCode, $body)
            }
            $payload = $body | ConvertFrom-Json
            if ($null -eq $payload -or $payload.code -ne 0 -or $null -eq $payload.data) {
                throw ("服务返回失败：{0}" -f $body)
            }

            $view = $payload.data
            $results += [pscustomobject]@{
                Code = $view.resourceCode
                Id = $view.id
                Version = $view.versionNo
                Status = $view.status
                Size = $view.fileSize
                KpIds = ($view.kpIds -join ',')
            }
            Write-Host ("   ok id={0} v{1} status={2} size={3}B kps=[{4}]" -f `
                    $view.id, $view.versionNo, $view.status, $view.fileSize, ($view.kpIds -join ','))
        } finally {
            $form.Dispose()
        }
    }
} finally {
    $client.Dispose()
}

Write-Host ''
Write-Host '上传结果：'
$results | Format-Table -AutoSize | Out-String | Write-Host
Write-Host '验证：Invoke-RestMethod "http://127.0.0.1:8084/api/v1/cases?kpId=5"'
Write-Host '重复执行本脚本不会新增重复资源；修改案例正文后重跑会生成新版本。'
