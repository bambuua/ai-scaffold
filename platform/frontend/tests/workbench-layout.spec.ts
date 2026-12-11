import { expect, test } from '@playwright/test'

test.use({ channel: 'chrome', viewport: { width: 1440, height: 900 } })
test.skip(process.env.WORKBENCH_BROWSER_TEST !== 'true', '仅连接 8101 工作台隔离环境')

test('最大化检查器时侧栏尺寸与分组状态保持，恢复后主区回到原位置', async ({ page }) => {
  await page.goto('http://127.0.0.1:8101/#organization')
  await page.getByText('引导管理员', { exact: true }).click()
  await page.getByRole('textbox', { name: '账号', exact: true }).fill('f08admin')
  await page.locator('input[type=password]').fill('F08.integration.password!')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  const nav = page.getByRole('navigation', { name: '功能导航' })
  const sidebar = page.locator('.reference-sidebar')
  const main = page.locator('.reference-content')
  await page.locator('main .el-table .name-button').first().click()
  const inspector = page.getByRole('complementary', { name: '对象检查器' })
  await expect(inspector).toBeVisible()
  const navSize = await sidebar.boundingBox()
  const navExpansion = await nav
    .locator('[aria-expanded]')
    .evaluateAll((nodes) => nodes.map((node) => node.getAttribute('aria-expanded')))
  const mainSize = await main.boundingBox()
  await inspector.getByRole('button', { name: '最大化检查器' }).click()
  expect(await sidebar.boundingBox()).toEqual(navSize)
  expect(await main.boundingBox()).toEqual(mainSize)
  expect(
    await nav
      .locator('[aria-expanded]')
      .evaluateAll((nodes) => nodes.map((node) => node.getAttribute('aria-expanded'))),
  ).toEqual(navExpansion)
  const inspectionSize = await inspector.boundingBox()
  expect(inspectionSize?.x).toBe(mainSize?.x)
  expect(inspectionSize?.width).toBeGreaterThan(mainSize?.width || 0)
  await expect(inspector.getByRole('tab', { name: /JSON|载荷/ })).toHaveCount(0)
  await inspector.getByRole('button', { name: '还原检查器' }).click()
  expect(await sidebar.boundingBox()).toEqual(navSize)
  expect(await main.boundingBox()).toEqual(mainSize)
})
