import { expect, test } from '@playwright/test'

test.use({ channel: 'chrome', viewport: { width: 1600, height: 1100 } })
test.skip(process.env.F06_BROWSER_TEST !== 'true', '仅连接8081的隔离库')

test('退役角色不出现在角色列表且旧接口拒绝授予', async ({ page }) => {
  await page.goto('http://127.0.0.1:8081')
  await page.getByText('引导管理员', { exact: true }).click()
  await page.getByRole('textbox', { name: '账号', exact: true }).fill('f06admin')
  await page.locator('input[type=password]').fill('F06.integration.password!')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await page.getByRole('link', { name: '角色权限', exact: true }).click()
  await expect(page.getByRole('row', { name: /平台管理员/ })).toHaveCount(0)
  await expect(page.getByRole('button', { name: '新增角色' })).toBeVisible()
  const rejected = await page.evaluate(async () => {
    const csrf = (await (await fetch('/api/v1/session/csrf')).json()).data
    return (await fetch('/api/v1/users/obsolete/platform-administrator', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token },
      body: JSON.stringify({ granted: true, reason: '验证退役入口' }),
    })).status
  })
  expect([403, 404, 410]).toContain(rejected)
})
