import { expect, test } from '@playwright/test'

test.use({ channel: 'chrome', viewport: { width: 1600, height: 1100 } })
test.skip(process.env.F06_BROWSER_TEST !== 'true', '仅连接8081隔离环境')

test('接口目录清空方法后重新查询第一页且不发送空筛选参数', async ({ page }) => {
  await page.goto('http://127.0.0.1:8081/#menus')
  await page.getByText('引导管理员', { exact: true }).click()
  await page.getByRole('textbox', { name: '账号', exact: true }).fill('f06admin')
  await page.locator('input[type=password]').fill('F06.integration.password!')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await page.getByRole('tab', { name: '接口目录（自动扫描）' }).click()
  const method = page.locator('.el-form-item').filter({ has: page.getByRole('combobox', { name: '方法', exact: true }) })
  await method.locator('.el-select__wrapper').click()
  await page.getByRole('option', { name: 'POST', exact: true }).click()
  const filtered = page.waitForResponse(response => response.url().includes('/api/v1/api-catalog?') && new URL(response.url()).searchParams.get('method') === 'POST')
  await page.getByRole('button', { name: '查询', exact: true }).click()
  const filteredData = (await (await filtered).json()).data
  expect(filteredData.total).toBeGreaterThan(0)
  await method.locator('.el-select').hover()
  const cleared = page.waitForResponse(response => response.url().includes('/api/v1/api-catalog?') && !new URL(response.url()).searchParams.has('method'))
  await method.locator('.el-select__clear').click()
  const response = await cleared
  expect(new URL(response.url()).searchParams.get('pageNum')).toBe('1')
  expect((await response.json()).data.total).toBeGreaterThan(filteredData.total)
})

