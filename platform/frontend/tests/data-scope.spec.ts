import { expect, test } from '@playwright/test'

test.use({ channel: 'chrome', viewport: { width: 1600, height: 1100 } })
test.skip(process.env.F05_BROWSER_TEST !== 'true', '仅连接8081的F05隔离库')

test('角色数据范围可预览并经身份确认保存', async ({ page }) => {
  await page.goto('http://127.0.0.1:8081')
  await page.getByText('引导管理员', { exact: true }).click()
  await page.getByRole('textbox', { name: '账号', exact: true }).fill('f05admin')
  await page.locator('input[type=password]').fill('F05.integration.password!')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await page.getByRole('link', { name: '角色权限', exact: true }).click()
  const name = '范围浏览器验证' + Date.now()
  const created = await page.evaluate(async (roleName) => {
    const csrf = (await (await fetch('/api/v1/session/csrf')).json()).data
    const response = await fetch('/api/v1/roles', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token },
      body: JSON.stringify({ code: 'f05.ui.' + Date.now(), name: roleName, sortOrder: 0 }),
    })
    return response.status
  }, name)
  expect(created).toBe(201)
  await page.getByRole('button', { name: '查询角色' }).click()
  await page
    .getByRole('row', { name: new RegExp(name) })
    .getByRole('button', { name: '详情与授权' })
    .click()
  await page.getByRole('tab', { name: '数据范围' }).click()
  await page.getByRole('button', { name: '加入范围草稿' }).click()
  await page
    .getByRole('row', { name: /机构.*限定范围/ })
    .getByText('开放读取', { exact: true })
    .click()
  await page.getByRole('textbox', { name: '变更原因' }).fill('验证角色数据范围保存')
  await page.getByRole('button', { name: '预览并保存范围' }).click()
  await page.getByRole('button', { name: '预览匹配对象' }).click()
  await expect(page.getByText('当前草稿无匹配对象')).toBeVisible()
  await page.getByRole('button', { name: '确认身份并保存' }).click()
  const auth = page.getByRole('dialog', { name: '确认管理员身份' })
  await auth.locator('input[type=password]').fill('F05.integration.password!')
  await auth.getByRole('button', { name: '验证身份' }).click()
  await expect(page.getByText('数据范围已保存')).toBeVisible()
  await expect(page.getByRole('row', { name: /机构.*开放读取/ }).first()).toBeVisible()
  await expect(page.getByRole('cell', { name: /本人所属机构.*开放期间暂停/ })).toBeVisible()
})
