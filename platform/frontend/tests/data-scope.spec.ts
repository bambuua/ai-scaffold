import { expect, test } from '@playwright/test'

test.use({ channel: 'chrome', viewport: { width: 1600, height: 1100 } })
test.skip(process.env.F05_BROWSER_TEST !== 'true', '仅连接8081的F05隔离库')

test('多组织、多用户和开放读取按适用资源保存', async ({ page }) => {
  page.setDefaultTimeout(6500)
  await page.goto('http://127.0.0.1:8081/#/roles')
  await page.getByText('引导管理员', { exact: true }).click()
  await page.getByRole('textbox', { name: '账号', exact: true }).fill('f05admin')
  await page.locator('input[type=password]').fill('F05.integration.password!')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await page.getByRole('button', { name: '查询角色' }).waitFor()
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
  await page.locator('main input').first().fill(name)
  await page.getByRole('button', { name: '查询角色' }).click()
  await page
    .getByRole('row', { name: new RegExp(name) })
    .getByRole('button', { name: '详情与授权' })
    .click()
  await page.getByRole('tab', { name: '资源授权' }).click()
  await expect(page.getByText('暂无已接入实例授权的资源类型')).toBeVisible()
  await page.getByRole('tab', { name: '数据范围' }).click()
  const form = page.locator('form.scope-section')
  const resources = form.locator('.el-checkbox-group')
  const nodes = page.locator('.el-select-dropdown:visible .el-tree-node__content').filter({
    has: page.locator('.el-checkbox:not(.is-disabled)'),
  })
  for (const [scope, targets] of [
    ['指定机构', ['机构', '用户']],
    ['指定部门', ['部门']],
  ] as const) {
    await form.locator('.el-select').first().click()
    await page.getByRole('option', { name: scope, exact: true }).click()
    await form.locator('.selector .el-select').click()
    await expect(nodes.nth(1)).toBeVisible()
    await nodes.nth(0).locator('.el-checkbox').click()
    await nodes.nth(1).locator('.el-checkbox').click()
    await page.keyboard.press('Escape')
    for (const target of targets) {
      await resources.getByText(target, { exact: true }).click()
    }
    await page.getByRole('button', { name: '加入范围草稿' }).click()
  }
  await form.locator('.el-select').first().click()
  await page.getByRole('option', { name: '指定用户', exact: true }).click()
  await form.getByRole('button', { name: '选择用户', exact: true }).click()
  const picker = page.getByRole('dialog', { name: '选择用户' })
  const userCheckboxes = picker.getByRole('checkbox', { name: /^选择用户 / })
  await expect(userCheckboxes).toHaveCount(15)
  const userRows = picker.locator('tbody tr')
  const first = (await userRows.first().getByRole('cell').nth(1).innerText()).trim()
  await userRows.first().locator('.el-checkbox').click()
  await picker.locator('.el-pagination').getByText('2', { exact: true }).click()
  await expect(userCheckboxes.first()).not.toHaveAccessibleName('选择用户 ' + first)
  await userRows.first().locator('.el-checkbox').click()
  await expect(picker.getByText('已选 2 位用户')).toBeVisible()
  await picker.getByRole('textbox', { name: '搜索用户' }).fill(first)
  await picker.getByRole('button', { name: '搜索', exact: true }).click()
  await expect(userCheckboxes).toHaveCount(1)
  await expect(userCheckboxes.first()).toBeChecked()
  await picker.getByRole('button', { name: '重置筛选' }).click()
  const institutionFilter = picker.getByRole('group', { name: '机构筛选' })
  const departmentFilter = picker.getByRole('group', { name: '部门筛选' })
  await expect(departmentFilter.getByRole('combobox')).toBeDisabled()
  const { department, organization } = await page.evaluate(async () => {
    const { data } = await (
      await fetch('/api/v1/organization-options?kind=DEPARTMENT&parentId=ROOT')
    ).json()
    const department = data.items[0]
    const { data: organization } = await (
      await fetch('/api/v1/institutions/' + department.institutionId)
    ).json()
    return { department, organization }
  })
  await institutionFilter.getByRole('combobox').fill(organization.code)
  const treeNodes = page.locator('.el-select-dropdown:visible .el-tree-node__content')
  const byInstitution = page.waitForRequest((request) => {
    const url = new URL(request.url())
    return url.pathname === '/api/v1/users' && !!url.searchParams.get('institutionId')
  })
  await treeNodes.filter({ hasText: organization.code }).first().click()
  expect(new URL((await byInstitution).url()).searchParams.get('pageNum')).toBe('1')
  await expect(departmentFilter.getByRole('combobox')).toBeEnabled()
  const departmentCandidates = page.waitForRequest((request) => {
    const url = new URL(request.url())
    return (
      url.pathname === '/api/v1/organization-options' &&
      url.searchParams.get('kind') === 'DEPARTMENT'
    )
  })
  await departmentFilter.getByRole('combobox').click()
  expect(new URL((await departmentCandidates).url()).searchParams.get('institutionId')).toBe(
    organization.id,
  )
  const byDepartment = page.waitForRequest((request) => {
    const url = new URL(request.url())
    return (
      url.pathname === '/api/v1/users' && url.searchParams.get('departmentId') === department.id
    )
  })
  await treeNodes.filter({ hasText: department.code }).first().click()
  expect(new URL((await byDepartment).url()).searchParams.get('institutionId')).toBe(
    organization.id,
  )
  await expect(picker.getByText('已选 2 位用户')).toBeVisible()
  await picker.getByRole('button', { name: '重置筛选' }).click()
  await expect(departmentFilter.getByRole('combobox')).toBeDisabled()
  await picker.getByRole('button', { name: '确认选择' }).click()
  await expect(form.getByText('已选 2 位用户')).toBeVisible()
  await resources.getByText('用户', { exact: true }).click()
  await page.getByRole('button', { name: '加入范围草稿' }).click()

  await form.locator('.el-select').first().click()
  await page.getByRole('option', { name: '本人所属机构', exact: true }).click()
  for (const target of ['机构', '部门', '用户']) {
    await resources.getByText(target, { exact: true }).click()
  }
  await page.getByRole('button', { name: '加入范围草稿' }).click()
  const rulesSection = page.locator('.scope-section').filter({
    has: page.getByRole('heading', { name: '已配置范围规则' }),
  })
  await expect(rulesSection.locator('tbody tr')).toHaveCount(7)
  await expect(rulesSection.getByRole('button', { name: '明细 (2)' })).toHaveCount(4)
  await rulesSection
    .locator('.el-select')
    .filter({
      has: page.getByRole('combobox', { name: '按资源筛选规则' }),
    })
    .click()
  await page.getByRole('option', { name: '用户', exact: true }).click()
  await expect(rulesSection.locator('tbody tr')).toHaveCount(3)
  await form.getByText('范围规则', { exact: true }).waitFor()
  await form.locator('.el-select').first().click()
  await page.getByRole('option', { name: '开放读取', exact: true }).click()
  await resources.getByText('用户', { exact: true }).click()
  await page.getByRole('button', { name: '加入范围草稿' }).click()
  await page.getByRole('textbox', { name: '变更原因' }).fill('验证多组织及多资源')
  await page.getByRole('button', { name: '预览并保存范围' }).click()
  const confirm = page.getByRole('dialog', { name: '确认范围变更' })
  await expect(confirm).toContainText('新增 11 条')
  await expect(confirm).toContainText('开放全部用户')
  await confirm.getByRole('button', { name: '确认保存' }).click()
  await expect(page.getByText('数据范围已保存', { exact: true })).toBeVisible()
  await expect(page.getByRole('heading', { name: '各资源访问方式' })).toHaveCount(0)
  await expect(
    page
      .getByText('开放读取生效时，此规则不限制查询。移除开放读取并保存后，此规则恢复生效。')
      .first(),
  ).toBeVisible()
  const openRow = page.getByRole('row', { name: /用户 · 开放读取/ })
  await expect(openRow).toBeVisible()
  await openRow.getByRole('button', { name: '移除' }).click()
  await page.getByRole('textbox', { name: '变更原因' }).fill('移除开放读取保留已有规则')
  await page.getByRole('button', { name: '预览并保存范围' }).click()
  await expect(confirm).toContainText('关闭用户开放读取')
  await confirm.getByRole('button', { name: '确认保存' }).click()
  await expect(openRow).toHaveCount(0)
  await expect(page.getByRole('cell', { name: /用户 · 指定用户/ })).toHaveCount(1)
  const group = rulesSection.getByRole('row', { name: /用户 · 指定用户/ })
  await group.getByRole('button', { name: '明细 (2)' }).click()
  const query = page.getByPlaceholder('搜索已配置对象').filter({ visible: true })
  await expect(page.locator('.scope-detail tbody tr')).toHaveCount(2)
  await page.locator('.scope-detail thead .el-checkbox').click()
  await page.getByRole('button', { name: '批量移除' }).click()
  await expect(page.getByText('确认后移除整个分组')).toBeVisible()
  await page.locator('.scope-detail').getByRole('button', { name: '取消' }).click()
  await group.getByRole('button', { name: '明细 (2)' }).click()
  await query.fill('no-match-9999999')
  await expect(page.locator('.scope-detail:visible').getByText('没有匹配的对象')).toBeVisible()
  await query.clear()
  await page
    .locator('.scope-detail tbody')
    .getByRole('button', { name: '移除', exact: true })
    .first()
    .click()
  await page.getByRole('button', { name: '确认修改' }).click()
  await expect(group.getByRole('button', { name: '移除' })).toBeVisible()
  await page.getByRole('textbox', { name: '变更原因' }).fill('只移除一位指定用户')
  await page.getByRole('button', { name: '预览并保存范围' }).click()
  await expect(confirm).toContainText('移除 1 条')
  await confirm.getByRole('button', { name: '确认保存' }).click()
  await expect(confirm).toBeHidden()
  await expect(group.getByRole('button', { name: '移除' })).toBeVisible()
})

test('角色资源授权面板使用隔离候选验证新增和撤销', async ({ page }) => {
  // 尚无生产业务类型，仅在浏览器内模拟对象接口，绝不把测试类型注册到正式目录。
  let codes: string[] = []
  let revision = 12
  await page.route('**/api/v1/resource-grants**', async (route) => {
    const request = route.request()
    const url = new URL(request.url())
    let data: unknown
    if (url.pathname.endsWith('/types'))
      data = [{ code: 'TEST_ASSET', name: '隔离资产', actions: { VIEW: '查看', USE: '使用' } }]
    else if (url.pathname.endsWith('/candidates'))
      data = { items: [{ id: 'asset-1', name: '工程模板' }], total: 1 }
    else if (request.method() === 'PUT') {
      expect(request.headers()['if-match']).toBe('"' + revision + '"')
      const body = request.postDataJSON()
      expect(body.target.subjectType).toBe('ROLE')
      expect(body.target.resourceId).toBe('asset-1')
      codes = body.actions
      data = { authRevision: ++revision }
    } else
      data = {
        authRevision: revision,
        page: {
          items: codes.length
            ? [
                {
                  name: '工程模板',
                  resourceId: 'asset-1',
                  subjectType: 'ROLE',
                  subjectId: url.searchParams.get('roleId'),
                  actions: codes.join(','),
                },
              ]
            : [],
          total: codes.length ? 1 : 0,
        },
      }
    await route.fulfill({ json: { code: 'SUCCESS', data } })
  })
  await page.goto('http://127.0.0.1:8081/#/roles')
  await page.getByText('引导管理员', { exact: true }).click()
  await page.getByRole('textbox', { name: '账号', exact: true }).fill('f05admin')
  await page.locator('input[type=password]').fill('F05.integration.password!')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await page.getByRole('button', { name: '查询角色' }).waitFor()
  await page.locator('main input').first().fill('范围浏览器验证')
  await page.getByRole('button', { name: '查询角色' }).click()
  await page
    .getByRole('row', { name: /范围浏览器验证/ })
    .first()
    .getByRole('button', { name: '详情与授权' })
    .click()
  await page.getByRole('tab', { name: '资源授权' }).click()
  const panel = page.locator('.grant-panel')
  await panel.getByRole('button', { name: '新增授权' }).click()
  await panel.getByRole('button', { name: '选择', exact: true }).click()
  await panel.getByText('查看', { exact: true }).click()
  async function submit() {
    await panel.getByPlaceholder('变更原因（2–200 字）').fill('验证授权面板')
    await panel.getByRole('button', { name: '预览变更' }).click()
    await panel.getByRole('button', { name: '确认保存' }).click()
  }
  await submit()
  await expect(panel.getByRole('cell', { name: '工程模板' })).toBeVisible()
  expect(codes).toEqual(['VIEW'])
  await panel.getByRole('button', { name: '编辑' }).click()
  await panel.getByText('查看', { exact: true }).click()
  await submit()
  await expect(panel.getByText('暂无直接授权')).toBeVisible()
  expect(codes).toEqual([])
})
