import { expect, test, type Page } from '@playwright/test'

test.use({ channel: 'chrome' })
test.skip(process.env.F08_BROWSER_TEST !== 'true', '仅连接 8094 F08 隔离环境')
const base = 'http://127.0.0.1:8094'

async function login(page: Page, route: string) {
  await page.goto(base + '/#/' + route)
  await page.getByText('引导管理员', { exact: true }).click()
  await page.getByRole('textbox', { name: '账号', exact: true }).fill('f08admin')
  await page.locator('input[type=password]').fill('F08.integration.password!')
  await page.getByRole('button', { name: '登录', exact: true }).click()
}

test('操作审计按结果筛选并查看结构化详情', async ({ page }) => {
  await login(page, 'audit-logs')
  await expect(page.getByRole('heading', { name: '操作审计' })).toBeVisible()
  await page.locator('.workbench-select').nth(1).click()
  await page.getByRole('option', { name: '成功', exact: true }).click()
  await page.locator('.workbench-select').nth(2).click()
  await page.getByRole('option', { name: '认证与会话', exact: true }).click()
  await page.getByRole('textbox', { name: '操作者', exact: true }).fill('f08admin')
  await page.getByRole('button', { name: '查询', exact: true }).click()
  const row = page.getByRole('row').filter({ hasText: '登录成功' }).first()
  await expect(row).toBeVisible()
  await expect(row).toContainText('f08admin')
  await expect(page.getByRole('columnheader', { name: '操作时间' })).toBeVisible()
  await row.getByRole('button', { name: '查看' }).click()
  await expect(page.getByRole('dialog')).toContainText('LOGIN_SUCCESS')
  await expect(page.getByRole('dialog')).toContainText('登录成功')
  await expect(page.getByRole('dialog')).toContainText('f08admin')
  await expect(page.getByRole('dialog')).toContainText('摘要')
})

test('安全概览展示实际会话策略并跳转到预筛选的审计页面', async ({ page }) => {
  await login(page, 'security-overview')
  await expect(page.getByRole('heading', { name: '安全概览' })).toBeVisible()
  await expect(page.getByText('数据库', { exact: true })).toBeVisible()
  await expect(page.getByText('本地登录失败', { exact: true })).toBeVisible()
  await page.getByRole('link', { name: '查看安全拒绝' }).click()
  await expect(page.getByRole('heading', { name: '操作审计' })).toBeVisible()
  await expect(page.locator('.workbench-select').nth(0)).toContainText('安全')
  await expect(page.locator('.workbench-select').nth(1)).toContainText('拒绝')
})
