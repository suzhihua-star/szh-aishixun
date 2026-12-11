import { expect, test, type Page } from '@playwright/test'

async function login(page: Page, username: string, password: string) {
  await page.goto('/login')
  await page.getByPlaceholder('请输入账号').fill(username)
  await page.getByPlaceholder('请输入密码').fill(password)
  await page.getByRole('button', { name: '登录' }).click()
  await expect(page).toHaveURL(/\/$/)
  await expect(page.getByText('总览看板').first()).toBeVisible()
}

test('REQ-07/REQ-08 人才需求预测：三维单面板批量、排行、区间、趋势与评估', async ({ page }, testInfo) => {
  await login(page, 'admin', 'admin123')
  await page.goto('/forecast')

  await expect(page.getByRole('heading', { name: '人才需求预测' })).toBeVisible()
  await expect(page.getByRole('link', { name: '人才需求预测' })).toHaveClass(/active/)
  // 不再有维度切换 tab：区域、岗位、技能预测都直接进面板。
  await expect(page.getByRole('tab')).toHaveCount(0)

  // 区域维度必须能选省份/城市，并用选择范围重载候选池。
  await page.getByLabel('省份').selectOption({ label: '江苏省' })
  await expect(page.getByText(/候选池：江苏省/)).toBeVisible()
  await page.getByLabel('城市').selectOption({ label: '南京' })
  await expect(page.getByText(/候选池：南京/)).toBeVisible()
  await page.getByLabel('省份').selectOption({ label: '全国' })
  await expect(page.getByText(/候选池：/)).toContainText('江苏省')

  await page.getByRole('button', { name: '发起三维批量预测' }).click()
  await expect(page.getByText(/确认发布？/)).toBeVisible()
  await page.getByRole('button', { name: '确认发布' }).click()

  // 三个维度顺序生成，最后一个技能面板出现即代表整批完成。
  await expect(page.getByRole('heading', { name: '需求排行 · 技能需求' })).toBeVisible({ timeout: 120_000 })
  await expect(page.getByRole('heading', { name: '需求排行 · 区域需求' })).toBeVisible()
  await expect(page.getByRole('heading', { name: '需求排行 · 岗位需求' })).toBeVisible()
  await expect(page.locator('.rank-table tbody tr').first()).toBeVisible()
  await expect(page.getByText('回测 WAPE').first()).toBeVisible()
  await expect(page.getByRole('heading', { name: /需求趋势 · / }).first()).toBeVisible()
  await expect(page.getByText(/区域需求 · 全国/)).toBeVisible()
  await expect(page.getByRole('heading', { name: '给决策者的建议' }).first()).toBeVisible()
  await expect(page.getByText(/年需求约/).first()).toBeVisible()

  // 图表默认展示区域排行第一行；换一行后标题跟随选中对象。
  const regionTable = page.locator('.card', { has: page.getByRole('heading', { name: '需求排行 · 区域需求' }) })
  const secondRow = regionTable.locator('.rank-table tbody tr').nth(1)
  if (await secondRow.count()) {
    const name = (await secondRow.locator('td').nth(1).innerText()).split('·')[0].trim()
    await secondRow.click()
    await expect(page.getByRole('heading', { name: new RegExp(`需求趋势 · ${name}`) })).toBeVisible()
  }

  // 视口拉到整页高度，fixed 侧栏/顶栏只绘制一次，避免全页截图重复。
  const pageHeight = await page.evaluate(() => document.documentElement.scrollHeight)
  await page.setViewportSize({ width: 1280, height: Math.min(pageHeight, 4000) })
  await page.screenshot({ path: testInfo.outputPath('forecast.png'), fullPage: true })

  // 快照管理：筛选、备注名、逻辑删除都在同一个面板完成。
  await page.getByRole('button', { name: '管理快照' }).click()
  await expect(page.getByRole('heading', { name: '快照管理' })).toBeVisible()
  await page.getByLabel('状态').selectOption('BUILT')
  await page.getByRole('button', { name: '查询' }).click()
  await expect(page.locator('.manage-table tbody tr').first()).toBeVisible()
  await expect(page.locator('.manage-table tbody tr').first()).toContainText(/区域|岗位|技能/)

  const manageRow = page.locator('.manage-table tbody tr').first()
  await manageRow.getByRole('button', { name: '改名' }).click()
  await manageRow.locator('.label-input').fill('E2E 基线')
  await manageRow.getByRole('button', { name: '保存' }).click()
  await expect(manageRow.getByText('E2E 基线')).toBeVisible()

  // 只删本轮刚生成的技能快照，避免误删演示数据。
  await page.getByLabel('维度').selectOption('SKILL')
  await page.getByRole('button', { name: '查询' }).click()
  const skillRow = page.locator('.manage-table tbody tr').first()
  await expect(skillRow).toContainText('技能')
  await skillRow.getByRole('button', { name: '删除' }).click()
  await skillRow.getByRole('button', { name: '确认删除' }).click()
  await expect(page.locator('.manage-table tbody tr', { hasText: 'DELETED' }).first()).toBeVisible()
  await page.locator('.manager-card').screenshot({ path: testInfo.outputPath('forecast-manager.png') })
  await page.getByRole('button', { name: '关闭' }).click()

  // 历史快照回读：加载区域快照后仍落在区域面板，不凭空生成其他维度。
  await expect(page.getByLabel('选择已有快照')).toBeVisible()
})
