import { expect, test } from '@playwright/test'

test.use({ channel: 'chrome', viewport: { width: 1600, height: 1100 } })
test.skip(process.env.F06_BROWSER_TEST !== 'true', '仅连接8081的F06专用库')

test('机构详情中预览覆盖成员并新增组织授权', async ({ page }) => {
  await page.goto('http://127.0.0.1:8081')
  await page.getByText('引导管理员', { exact: true }).click()
  await page.getByRole('textbox', { name: '账号', exact: true }).fill('f06admin')
  await page.locator('input[type=password]').fill('F06.integration.password!')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await page.getByRole('link', { name: '组织管理', exact: true }).click()
  const stamp = Date.now()
  const orgName = '组织授权浏览器' + stamp
  const roleName = '组织只读角色' + stamp
  const result = await page.evaluate(async ({ stamp, orgName, roleName }) => {
    const csrf = (await (await fetch('/api/v1/session/csrf')).json()).data
    const post = (url: string, body: unknown) => fetch(url, {
      method: 'POST', headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token },
      body: JSON.stringify(body),
    })
    const org = await post('/api/v1/institutions', { code: 'F06WEB' + stamp, name: orgName, typeCode: 'BRANCH', sortOrder: 0 })
    const role = await post('/api/v1/roles', { code: 'f06.web.' + stamp, name: roleName, sortOrder: 0 })
    return [org.status, role.status]
  }, { stamp, orgName, roleName })
  expect(result).toEqual([201, 201])
  await page.getByRole('button', { name: '查询', exact: true }).click()
  await page.getByRole('button', { name: orgName, exact: true }).click()
  await page.getByRole('tab', { name: '角色授权' }).click()
  await page.getByRole('button', { name: '新增组织授权' }).click()
  await page.getByPlaceholder('搜索角色名称或编码').fill(roleName)
  await page.getByRole('button', { name: '查询候选角色' }).click()
  await page.getByText(roleName, { exact: true }).click()
  await page.getByRole('button', { name: '预览覆盖成员' }).click()
  await expect(page.getByText(/当前覆盖 0 人/)).toBeVisible()
  await page.getByRole('textbox', { name: '变更原因' }).fill('验证组织授权流程')
  await page.getByRole('button', { name: '确认提交' }).click()
  await expect(page.getByRole('cell', { name: roleName })).toBeVisible()
  await expect(page.getByRole('dialog', { name: '确认管理员身份' })).toHaveCount(0)
})


