import { expect, test } from '@playwright/test'

test.use({ channel: 'chrome', viewport: { width: 1600, height: 1100 } })
test.skip(process.env.F06_BROWSER_TEST !== 'true', '仅连接8081隔离环境')

test('按模块批量选择只修改当前可授权的接口草稿', async ({ page }) => {
  await page.goto('http://127.0.0.1:8081/#roles')
  await page.getByText('引导管理员', { exact: true }).click()
  await page.getByRole('textbox', { name: '账号', exact: true }).fill('f06admin')
  await page.locator('input[type=password]').fill('F06.integration.password!')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page.getByRole('button', { name: '查询角色' })).toBeVisible()
  const stamp = Date.now()
  const roleName = '批量接口验证' + stamp
  expect(await page.evaluate(async ({ stamp, roleName }) => {
    const csrf = (await (await fetch('/api/v1/session/csrf')).json()).data
    return (await fetch('/api/v1/roles', { method: 'POST', headers: {
      'Content-Type': 'application/json', [csrf.headerName]: csrf.token,
    }, body: JSON.stringify({ code: 'bulk.api.' + stamp, name: roleName, sortOrder: 0 }) })).status
  }, { stamp, roleName })).toBe(201)
  await page.getByPlaceholder('搜索角色').fill(roleName)
  await page.getByRole('button', { name: '查询角色' }).click()
  await page.getByRole('row', { name: new RegExp(roleName) }).getByRole('button', { name: '详情与授权' }).click()
  await page.getByRole('tab', { name: '功能授权' }).click()
  const module = page.locator('.el-select').filter({ has: page.getByRole('combobox', { name: '接口所属模块' }) })
  async function selectModule(name: string) {
    await module.locator('.el-select__wrapper').click()
    await page.getByRole('option', { name, exact: true }).click()
  }
  await selectModule('用户管理')
  await page.getByRole('button', { name: '全选当前结果' }).click()
  await expect(page.getByText(/当前结果已选 [1-9]\d* \/ [1-9]\d* 个可授权接口/)).toBeVisible()
  await selectModule('组织管理')
  await expect(page.getByText(/当前结果已选 0 \/ [1-9]\d* 个可授权接口/)).toBeVisible()
  await page.getByRole('button', { name: '全选当前结果' }).click()
  await page.getByRole('button', { name: '取消当前结果' }).click()
  await selectModule('用户管理')
  await expect(page.getByText(/当前结果已选 [1-9]\d* \/ [1-9]\d* 个可授权接口/)).toBeVisible()
})
