import { test, expect } from '@playwright/test'
const baseUrl = process.env.F01_BROWSER_URL || 'http://127.0.0.1:8081'
if (!/^http:\/\/127\.0\.0\.1:(8081)$/.test(baseUrl)) throw new Error('仅允许本地专用验证服务')
// 仅针对8081专用f01_verification_test库运行；禁止向用户预览库写入夹具。
test.use({ channel: 'chrome', viewport: { width: 1440, height: 1000 } })
test.skip(process.env.F01_BROWSER_TEST !== 'true', '需要显式启用本地数据库浏览器验证')
test('管理列表使用总数、数据库页码和每页条数', async ({ page }, testInfo) => {
  const prefix = `PAGE_${Date.now()}_`
  try {
    await page.goto(baseUrl)
    await page.getByRole('textbox').first().fill('f01admin')
    await page.locator('input[type=password]').fill(process.env.F01_BROWSER_PASSWORD || '')
    await page.getByRole('button', { name: '登录', exact: true }).click()
    await expect(page.locator('.el-pagination')).toBeVisible()
    const request = page.request
    const csrf = (await (await request.get(baseUrl + '/api/v1/session/csrf')).json()).data
    for (let i = 1; i <= 25; i++) {
      const res = await request.post(baseUrl + '/api/v1/institutions', {
        headers: { [csrf.headerName]: csrf.token },
        data: {
          code: `${prefix}${String(i).padStart(2, '0')}`,
          name: `${prefix}分页验证${String(i).padStart(2, '0')}`,
          typeCode: 'BRANCH',
          sortOrder: 0,
        },
      })
      expect(res.status()).toBe(201)
    }
    await page.getByRole('textbox', { name: '搜索名称或编码' }).fill(prefix)
    await page.getByRole('textbox', { name: '搜索名称或编码' }).press('Enter')
    await expect(page.locator('.el-pagination__total')).toContainText('25')
    await expect(page.locator('.el-table__body-wrapper tbody tr')).toHaveCount(20)
    const second = page.waitForResponse(
      (r) => r.url().includes('/api/v1/institutions?') && r.url().includes('pageNum=2'),
    )
    await page.locator('.el-pagination .btn-next').click()
    const response = await second
    const body = await response.json()
    expect(body.data.total).toBe(25)
    expect(body.data.pageNum).toBe(2)
    expect(body.data.pageSize).toBe(20)
    await expect(page.locator('.el-table__body-wrapper tbody tr')).toHaveCount(5)
    await page.locator('.el-pagination .el-select').click()
    await page.getByRole('option', { name: '10条/页' }).click()
    await expect(page.locator('.el-table__body-wrapper tbody tr')).toHaveCount(10)
    await expect(page.locator('.el-pager .is-active')).toHaveText('1')
    await page.locator('.el-pagination__jump input').fill('3')
    await page.locator('.el-pagination__jump input').press('Enter')
    await expect(page.locator('.el-pager .is-active')).toHaveText('3')
    await expect(page.locator('.el-table__body-wrapper tbody tr')).toHaveCount(5)
    await page.screenshot({ path: testInfo.outputPath('pagination.png'), fullPage: true })
    console.log('PASS: 真实登录、25条筛选总数、第二页5条、每页10条且重置第一页、跳至第三页')
  } finally {
    await page.close()
  }
})

test('真实表单完成机构编辑、启停原因审计及独立部门创建', async ({ page }, testInfo) => {
  const code = 'UI_' + Date.now()
  const name = '机构流程' + Date.now()
  const pageErrors: string[] = []
  page.on('pageerror', (error) => pageErrors.push(error.message))
  await page.goto(baseUrl)
  await page.getByRole('textbox').first().fill('f01admin')
  await page.locator('input[type=password]').fill(process.env.F01_BROWSER_PASSWORD || '')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await page.getByRole('button', { name: '新建机构', exact: true }).click()
  let dialog = page.getByRole('dialog')
  await dialog.getByLabel('编码', { exact: true }).fill(code)
  await dialog.getByLabel('名称', { exact: true }).fill(name)
  await dialog.getByLabel('联系人', { exact: true }).fill('测试联系人')
  await dialog.getByLabel('联系电话', { exact: true }).fill('010-12345678')
  const created = page.waitForResponse(
    (r) => r.url().endsWith('/api/v1/institutions') && r.request().method() === 'POST',
  )
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  const body = await (await created).json()
  expect(body.code).toBe('SUCCESS')
  const id = body.data.id
  await expect(dialog).not.toBeVisible()
  const search = page.getByRole('textbox', { name: '搜索名称或编码' })
  await search.fill(code)
  await search.press('Enter')
  let row = page.locator('.el-table__body-wrapper tr').filter({ hasText: code })
  await expect(row).toHaveCount(1)
  await row.getByRole('button', { name: '编辑', exact: true }).click()
  dialog = page.getByRole('dialog')
  await dialog.getByLabel('名称', { exact: true }).fill(name + '已编辑')
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  await expect(dialog).not.toBeVisible()
  await expect(row).toContainText('已编辑')
  await row.getByRole('button', { name: '停用', exact: true }).click()
  dialog = page.getByRole('dialog')
  await dialog.getByRole('textbox', { name: '操作原因（选填）' }).fill('浏览器验证组织调整')
  await dialog.getByRole('button', { name: '确认停用', exact: true }).click()
  await expect(dialog).not.toBeVisible()
  await expect(row.getByRole('button', { name: '启用', exact: true })).toBeVisible()
  const audit = await (
    await page.request.get(baseUrl + '/api/v1/organization-metadata/audits?objectId=' + id)
  ).json()
  const disabled = audit.data.find((entry: { action: string }) => entry.action === 'DISABLED')
  expect(JSON.parse(disabled.detail).reason).toBe('浏览器验证组织调整')
  await row.locator('.name-button').click()
  const drawer = page.locator('.el-drawer')
  await drawer.getByRole('tab', { name: '操作记录', exact: true }).click()
  const auditRow = drawer.locator('.el-table__body-wrapper tr').filter({ hasText: 'DISABLED' })
  await expect(auditRow).toHaveCount(1)
  await auditRow.locator('.el-table__expand-icon').click()
  await expect(drawer.locator('.audit-data')).toContainText('浏览器验证组织调整')
  await expect(drawer.locator('.audit-data')).not.toContainText('010-12345678')
  await drawer.locator('.el-drawer__close-btn').click()
  await expect(drawer).not.toBeVisible()
  await row.getByRole('button', { name: '启用', exact: true }).click()
  await page.getByRole('dialog').getByRole('button', { name: '确认启用', exact: true }).click()
  await expect(page.getByRole('dialog')).not.toBeVisible()
  await page
    .locator('.el-tree-node__content')
    .filter({ hasText: name + '已编辑' })
    .click()
  await expect(page.locator('.el-pagination__total')).toContainText('1')
  await page.getByRole('tab', { name: '部门管理', exact: true }).click()
  await page.getByRole('button', { name: '新建部门', exact: true }).click()
  dialog = page.getByRole('dialog')
  await expect(dialog.getByLabel('联系人', { exact: true })).toHaveCount(0)
  await dialog.getByLabel('编码', { exact: true }).fill(code + '_DEPT')
  await dialog.getByLabel('名称', { exact: true }).fill('独立部门' + code)
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  await expect(dialog).not.toBeVisible()
  row = page.locator('.el-table__body-wrapper tr').filter({ hasText: code + '_DEPT' })
  await expect(row).toHaveCount(1)
  const filteredDownload = page.waitForEvent('download')
  const filteredResponse = page.waitForResponse((response) => {
    const url = new URL(response.url())
    return (
      url.pathname === '/api/v1/organization-exports' &&
      url.searchParams.get('kind') === 'DEPARTMENT' &&
      url.searchParams.get('institutionId') === id
    )
  })
  await page.getByRole('button', { name: '导出当前结果', exact: true }).click()
  expect((await filteredResponse).status()).toBe(200)
  expect((await filteredDownload).suggestedFilename()).toBe('组织筛选结果.xlsx')
  const download = page.waitForEvent('download')
  await page.getByRole('button', { name: '导出全部', exact: true }).click()
  const workbook = await download
  expect(workbook.suggestedFilename()).toBe('组织结构.xlsx')
  await workbook.saveAs(testInfo.outputPath('export.xlsx'))
  expect(pageErrors).toEqual([])
  await page.screenshot({ path: testInfo.outputPath('department-created.png'), fullPage: true })
  await page.getByRole('button', { name: '退出', exact: true }).click()
  await expect(page.getByRole('heading', { name: '登录研发平台' })).toBeVisible()
})

