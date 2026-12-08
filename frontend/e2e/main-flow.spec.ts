import { expect, test, type Page } from '@playwright/test'
import { mkdtempSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'

async function login(page: Page, username: string, password: string) {
  await page.goto('/login')
  await page.getByPlaceholder('请输入账号').fill(username)
  await page.getByPlaceholder('请输入密码').fill(password)
  await page.getByRole('button', { name: '登录' }).click()
  await expect(page).toHaveURL(/\/$/)
  await expect(page.getByText('总览看板').first()).toBeVisible()
}

function writeCsv(name: string): string {
  const dir = mkdtempSync(join(tmpdir(), 'industry-e2e-'))
  // 文件名参与幂等指纹（INV-08），每次运行必须不同，否则会复用旧批次
  const file = join(dir, `e2e-import-${Date.now()}.csv`)
  writeFileSync(
    file,
    ['公司名称,岗位名称,省份,城市,发布日期,最低月薪,最高月薪,职位描述',
      `${name},Java开发工程师,江苏,南京,2024-08-01,9000,15000,负责后端服务开发与接口设计，熟悉Java与MySQL`,
      `${name},前端开发工程师,江苏,南京,2024-08-02,8000,14000,负责Vue前端页面与组件开发，熟悉TypeScript`
    ].join('\n'),
    'utf8'
  )
  return file
}

test('T063 主链路：导入 → 追溯 → 复核 → 统计 → 预测页', async ({ page }) => {
  await login(page, 'admin', 'admin123')

  const company = `E2E企业${Date.now()}`
  const csv = writeCsv(company)

  await page.goto('/imports')
  await page.locator('input[type="file"]').setInputFiles(csv)
  await expect(page.locator('.file-chip')).toContainText('2 行')
  await page.getByRole('button', { name: '校验并入库' }).click()
  await expect(page.locator('.card-title').filter({ hasText: '处理结果' })).toBeVisible({ timeout: 30_000 })
  await expect(page.locator('.error')).toHaveCount(0)

  await page.goto('/masterdata')
  await page.getByPlaceholder('按企业或岗位名称筛选').fill(company)
  await page.getByRole('button', { name: '查询', exact: true }).click()
  await expect(page.getByText(company).first()).toBeVisible()
  await page.getByRole('button', { name: '查看' }).first().click()
  await expect(page.getByText(/来源|批次|导入时间/).first()).toBeVisible()

  await page.goto('/reviews')
  await expect(page.getByText('待复核').first()).toBeVisible()
  const approve = page.getByRole('button', { name: '通过' }).first()
  if (await approve.isVisible().catch(() => false)) {
    const rowsBefore = await page.locator('table tbody tr').count()
    await approve.click()
    await expect(page.locator('table tbody tr')).toHaveCount(Math.max(rowsBefore - 1, 0), { timeout: 20_000 })
  }

  await page.goto('/analysis')
  await page.getByPlaceholder('江苏').fill('江苏')
  await page.getByRole('button', { name: '生成快照' }).click()
  await expect(page.getByRole('heading', { name: '热度与关联分析' })).toBeVisible()
  await expect(page.locator('.error')).toHaveCount(0)

  await page.goto('/forecast')
  await expect(page.getByRole('button', { name: '发起预测' })).toBeVisible()
  await expect(page.getByText(/样本/).first()).toBeVisible({ timeout: 15_000 })
})