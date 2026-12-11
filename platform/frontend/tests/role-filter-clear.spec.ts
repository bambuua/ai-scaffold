import { expect, test } from '@playwright/test'

test.use({ channel: 'chrome', viewport: { width: 1600, height: 1100 } })
test.skip(process.env.F06_BROWSER_TEST !== 'true', '仅连接8081隔离环境')

test('角色列表清空状态后重新查询第一页且不发送空筛选参数', async ({ page }) => {
  await page.goto('http://127.0.0.1:8081/#roles')
  await page.getByText('引导管理员', { exact: true }).click()
  await page.getByRole('textbox', { name: '账号', exact: true }).fill('f06admin')
  await page.locator('input[type=password]').fill('F06.integration.password!')
  await page.getByRole('button', { name: '登录', exact: true }).click()

  const method = page.locator('.el-form-item').filter({ has: page.getByRole('combobox', { name: '状态', exact: true }) })
  await method.locator('.el-select__wrapper').click()
  await page.getByRole('option', { name: '停用', exact: true }).click()
  const filtered = page.waitForResponse(response => response.url().includes('/api/v1/roles?') && new URL(response.url()).searchParams.get('status') === 'DISABLED')
  await page.getByRole('button', { name: '查询角色', exact: true }).click()
  const filteredData = (await (await filtered).json()).data
  expect(filteredData.total).toBeGreaterThanOrEqual(0)
  await method.locator('.el-select').hover()
  const cleared = page.waitForResponse(response => response.url().includes('/api/v1/roles?') && !new URL(response.url()).searchParams.has('status'))
  await method.locator('.el-select__clear').click()
  const response = await cleared
  expect(new URL(response.url()).searchParams.get('pageNum')).toBe('1')
  expect((await response.json()).data.total).toBeGreaterThan(filteredData.total)
})



