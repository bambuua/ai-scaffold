import { expect, test } from '@playwright/test'

test.use({ channel: 'chrome', viewport: { width: 1280, height: 760 } })
test.skip(process.env.WORKBENCH_TABLE_TEST !== 'true', '仅连接工作台隔离环境')

test('组织列表纵滑时表头、分割线和分页保持在列表内', async ({ page }) => {
  // 使用真实响应结构填充长表格，隔离库无需预先写入测试数据。
  await page.route((url) => url.pathname === '/api/v1/institutions' && url.searchParams.get('pageSize') === '20', async (route) => {
    const response = await route.fetch()
    const envelope = await response.json()
    const template = envelope.data.items[0]
    envelope.data.items = Array.from({ length: 20 }, (_, index) => ({
      ...template,
      id: String(10000 + index),
      name: '超长机构名称'.repeat(5) + index,
      code: String(100000000000 + index),
    }))
    envelope.data.total = 20
    await route.fulfill({ response, json: envelope })
  })
  await page.goto(`http://127.0.0.1:${process.env.WORKBENCH_TEST_PORT || 8121}/#/organization`)
  await page.getByText('引导管理员', { exact: true }).click()
  await page.getByRole('textbox', { name: '账号', exact: true }).fill('f08admin')
  await page.locator('input[type=password]').fill('F08.integration.password!')
  await page.getByRole('button', { name: '登录', exact: true }).click()

  const panel = page.locator('.directory-main')
  const table = panel.locator('.el-table').first()
  const header = table.locator('.el-table__header-wrapper')
  const body = table.locator('.el-table__body-wrapper .el-scrollbar__wrap')
  await expect(table.locator('tbody tr')).toHaveCount(20)
  const headerBefore = await header.boundingBox()
  await body.evaluate((node) => { node.scrollTop = node.scrollHeight })
  await expect.poll(() => body.evaluate((node) => node.scrollTop)).toBeGreaterThan(0)
  expect(await header.boundingBox()).toEqual(headerBefore)
  await expect(header).toHaveCSS('background-color', 'rgb(248, 250, 252)')
  await expect(panel.locator('.el-pagination')).toBeInViewport()
})
