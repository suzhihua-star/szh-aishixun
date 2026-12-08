param(
  [string]$Text = '负责后端开发，熟悉 Java、Spring Boot 与 MySQL，有分布式系统经验；参与需求评审与线上排障。',
  [string]$Model = 'mimo-v2.6-flash'
)

# 真实调用一次 MiMo，验证 Key、网络与结构化输出。
# 用法：$env:MIMO_API_KEY='sk-...'; powershell -ExecutionPolicy Bypass -File scripts\mimo_smoke.ps1

if (-not $env:MIMO_API_KEY) {
  Write-Host '缺少 MIMO_API_KEY：先执行 $env:MIMO_API_KEY=''sk-...''（只放当前会话）' -ForegroundColor Yellow
  exit 2
}

$system = @'
你是岗位技能抽取助手。从岗位描述里抽取技能、工具与工程能力，输出 JSON：
{"candidates":[{"skillName":"技能名","candidateType":"TECH|TOOL|ENGINEERING|DOMAIN|GENERAL","confidence":0到1,"evidence":"原文片段"}]}
只输出 JSON，不要 Markdown 围栏；evidence 必须逐字来自原文，不得编造。
'@

$body = @{
  model = $Model
  temperature = 0.2
  max_completion_tokens = 800
  response_format = @{ type = 'json_object' }
  messages = @(
    @{ role = 'system'; content = $system },
    @{ role = 'user'; content = (@{ text = $Text; title = '后端开发工程师' } | ConvertTo-Json -Compress) }
  )
} | ConvertTo-Json -Depth 8 -Compress

$bytes = [System.Text.Encoding]::UTF8.GetBytes($body)
try {
  $resp = Invoke-RestMethod -Uri 'https://api.xiaomimimo.com/v1/chat/completions' -Method Post `
    -Headers @{ 'api-key' = $env:MIMO_API_KEY } -ContentType 'application/json; charset=utf-8' `
    -Body $bytes -TimeoutSec 60
} catch {
  Write-Host ('调用失败：' + $_.Exception.Message) -ForegroundColor Red
  if ($_.ErrorDetails.Message) { Write-Host $_.ErrorDetails.Message }
  exit 1
}

$content = $resp.choices[0].message.content
Write-Host ('model=' + $resp.model + '  tokens(in/out)=' + $resp.usage.prompt_tokens + '/' + $resp.usage.completion_tokens) -ForegroundColor Cyan
Write-Host $content
