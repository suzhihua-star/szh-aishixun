// 批量把待复核抽取结果全部通过：分页取 PENDING，逐条 POST approve。
// 幂等：已是 APPROVED 的会返回业务错误，脚本只统计，不重复处理。
const base = 'http://127.0.0.1:18080/api/v1'

const login = await fetch(`${base}/auth/login`, {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ username: 'admin', password: 'admin123' })
}).then(r => r.json())
if (login.code !== 0) {
  console.error('login failed', login)
  process.exit(1)
}
const headers = { Authorization: `Bearer ${login.data.token}`, 'Content-Type': 'application/json' }

let approved = 0
let failed = 0
for (let page = 0; page < 200; page++) {
  const res = await fetch(`${base}/extract/results?status=PENDING&limit=200`, { headers }).then(r => r.json())
  if (res.code !== 0) {
    console.error('list failed', res)
    process.exit(1)
  }
  const rows = res.data || []
  if (rows.length === 0) break
  for (const row of rows) {
    const r = await fetch(`${base}/extract/results/${row.id}/approve`, { method: 'POST', headers, body: '{}' }).then(x => x.json())
    if (r.code === 0) approved++
    else {
      failed++
      if (failed <= 3) console.error('approve failed', row.id, r.code, r.message)
    }
  }
  console.log(`page ${page + 1}: ${rows.length} handled, approved=${approved}, failed=${failed}`)
}
console.log(`DONE approved=${approved} failed=${failed}`)
