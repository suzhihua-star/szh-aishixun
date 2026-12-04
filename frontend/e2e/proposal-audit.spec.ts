import { expect, test } from '@playwright/test'

test('T064 建议与审计：依据链 → 评审 → 导出 → 越权拦截', async ({ page }) => {
  test.setTimeout(120_000)
  await page.goto('/login')
  await page.getByPlaceholder('请输入账号').fill('admin')
  await page.getByPlaceholder('请输入密码').fill('admin123')
  await page.getByRole('button', { name: '登录' }).click()
  await expect(page).toHaveURL(/\/$/)

  await page.goto('/proposals')
  await expect(page.getByRole('heading', { name: '年度建议' })).toBeVisible()
  await expect(page.getByRole('link', { name: '查看' }).first()).toBeVisible({ timeout: 20_000 })

  await page.getByRole('link', { name: '查看' }).first().click()
  await expect(page.getByRole('heading', { name: '建议详情' })).toBeVisible()
  await expect(page.getByText(/依据链|统计快照|预测结果/).first()).toBeVisible()

  // DRAFT 时才出现「提交评审」；已提交则跳过（避免对不存在的按钮等待 30s）
  const submit = page.getByRole('button', { name: '提交评审' })
  if (await submit.count()) {
    await submit.click()
    await expect(page.getByText(/SUBMITTED|评审中/).first()).toBeVisible({ timeout: 15_000 })
  }

  await page.goto('/audit')
  await expect(page.getByRole('heading', { name: '审计日志' })).toBeVisible()
  await expect(page.locator('table tbody tr').first()).toBeVisible()
  const downloadPromise = page.waitForEvent('download')
  await page.getByRole('button', { name: '导出 CSV' }).click()
  await page.getByRole('button', { name: '下载 CSV' }).click()
  const download = await downloadPromise
  expect(download.suggestedFilename()).toMatch(/\.csv$/)

  // Edge 下载后可能切到下载列表页，回到应用内再退出
  await page.goto('/audit')
  await page.getByRole('button', { name: '退出登录' }).click()
  await expect(page).toHaveURL(/\/login/)

  await page.getByPlaceholder('请输入账号').fill('teacher')
  await page.getByPlaceholder('请输入密码').fill('teach123')
  await page.getByRole('button', { name: '登录' }).click()
  await expect(page).toHaveURL(/\/$/)
  await page.goto('/system/users')
  await expect(page.getByText('无权访问')).toBeVisible()
})
