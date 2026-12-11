import { expect, test } from '@playwright/test'
test.use({ channel: 'chrome', viewport: { width: 1600, height: 1100 } })
test.skip(process.env.F06_BROWSER_TEST !== 'true', '仅连接8081隔离环境')

test('自定义账号使用明确授予的角色创建入口', async ({ page }) => {
  await page.goto('http://127.0.0.1:8081/#roles')
  await page.getByText('引导管理员', { exact: true }).click()
  await page.getByRole('textbox', { name: '账号', exact: true }).fill('f06admin')
  await page.locator('input[type=password]').fill('F06.integration.password!')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page.getByRole('button', { name: '新增角色' })).toBeVisible()
  const suffix = Date.now()
  const username = 'f06delegated' + suffix
  const password = 'F06.delegated.password!'
  const fixture = await page.evaluate(
    async ({ suffix, username, password }) => {
      const req = async (path: string, method = 'GET', body?: unknown, version?: number) => {
        const headers: Record<string, string> = { 'Content-Type': 'application/json' }
        if (method !== 'GET') {
          const csrf = (await (await fetch('/api/v1/session/csrf')).json()).data
          headers[csrf.headerName] = csrf.token
        }
        if (version !== undefined) headers['If-Match'] = '"' + version + '"'
        const response = await fetch(path, {
          method,
          headers,
          body: body ? JSON.stringify(body) : undefined,
        })
        if (!response.ok)
          throw new Error(path + ' ' + response.status + ' ' + (await response.text()))
        return response.status === 204 ? null : (await response.json()).data
      }
      const org = await req('/api/v1/institutions', 'POST', {
        code: 'DWEB' + suffix,
        name: '委托验收机构' + suffix,
        typeCode: 'BRANCH',
        sortOrder: 0,
      })
      const account = await req('/api/v1/users', 'POST', {
        username,
        institutionId: org.id,
        displayName: '角色维护验收',
      })
      const role = await req('/api/v1/roles', 'POST', {
        code: 'dweb.' + suffix,
        name: '仅可创建角色' + suffix,
        sortOrder: 0,
      })
      const path = '/api/v1/roles/' + role.id + '/resource-grants'
      const draft = await req(path)
      const nodes = draft.nodes as { id: string; pageKey: string; actionKey: string }[]
      const apis = draft.apis as { id: string; method: string; path: string }[]
      await req(
        path,
        'PUT',
        {
          menuIds: nodes.filter((n) => n.pageKey === 'roles').map((n) => n.id),
          buttonIds: nodes.filter((n) => n.actionKey === 'rbac.role.create').map((n) => n.id),
          apiIds: apis
            .filter((a) => a.path === '/api/v1/roles' && ['POST', 'GET'].includes(a.method))
            .map((a) => a.id),
          menuRevision: draft.menuRevision,
          reason: '浏览器角色入口验证',
        },
        draft.authRevision,
      )
      const assignment = '/api/v1/users/' + account.id + '/roles'
      const current = await req(assignment)
      await req(
        assignment,
        'PUT',
        { roleIds: [role.id], reason: '配置测试角色' },
        current.authRevision,
      )
      const ticket = await req('/api/v1/users/' + account.id + '/password-tickets', 'POST', {
        version: 0,
        purpose: 'INITIAL_PASSWORD',
        reason: '隔离验证初始密码',
      })
      const token = new URLSearchParams(new URL(ticket.setupUrl).hash.split('?')[1]).get('token')
      await req('/api/v1/session/logout', 'POST')
      await req('/api/v1/auth/password-tickets/consume', 'POST', {
        token,
        newPassword: password,
        confirmPassword: password,
      })
      return role.name
    },
    { suffix, username, password },
  )
  await page.reload()
  await page.getByRole('textbox', { name: '账号', exact: true }).fill(username)
  await page.locator('input[type=password]').fill(password)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await page.getByPlaceholder('搜索角色').fill(fixture)
  await page.getByRole('button', { name: '查询角色' }).click()
  await expect(
    page
      .getByRole('row', { name: new RegExp(fixture) })
      .getByRole('button', { name: '编辑', exact: true }),
  ).toHaveCount(0)
  await page.getByRole('button', { name: '新增角色' }).click()
  const form = page.getByRole('dialog', { name: '新增角色' })
  await form.getByRole('textbox', { name: /编码/ }).fill('created.by.user.' + suffix)
  await form.getByRole('textbox', { name: /名称/ }).fill('普通账号成功创建' + suffix)
  await form.getByRole('button', { name: /保存/ }).click()
  await expect(form).toBeHidden()
})
