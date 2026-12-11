import { test, expect } from '@playwright/test'
// 专用验证服务使用f01_verification_test；禁止向用户预览8080写入夹具。
const base = 'http://127.0.0.1:8081'
test.use({ channel: 'chrome', viewport: { width: 1440, height: 1000 } })
test.skip(process.env.F01_BROWSER_TEST !== 'true', '需要专用数据库验证服务')
test('树选择支持逐层展开、搜索祖先路径、回显及循环目标禁选', async ({ page }, info) => {
  const errors: string[] = []
  page.on('pageerror', e => errors.push(e.message))
  await page.goto(base)
  await page.getByRole('textbox').first().fill('f01admin')
  await page.locator('input[type=password]').fill(process.env.F01_BROWSER_PASSWORD || '')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page.locator('.el-pagination')).toBeVisible()
  const csrf = (await (await page.request.get(base + '/api/v1/session/csrf')).json()).data
  const suffix = Date.now().toString()
  const create = async (code: string, name: string, parentId?: string) => {
    const response = await page.request.post(base + '/api/v1/institutions', {
      headers: { [csrf.headerName]: csrf.token }, data: { code, name, parentId, typeCode: 'BRANCH', sortOrder: 0 },
    })
    expect(response.status()).toBe(201)
    return (await response.json()).data
  }
  const root = await create('TR' + suffix, '树根' + suffix)
  const child = await create('TC' + suffix, '树子' + suffix, root.id)
  const leaf = await create('TL' + suffix, '孙节点' + suffix, child.id)
  await page.reload()
  const search = page.getByRole('textbox', { name: '搜索名称或编码' })
  await search.fill(child.code); await search.press('Enter')
  const row = page.locator('.el-table__body-wrapper tr').filter({ hasText: child.code })
  await row.getByRole('button', { name: '调整层级', exact: true }).click()
  const dialog = page.getByRole('dialog')
  const select = dialog.locator('.el-select')
  await expect(select).toContainText(root.name)
  await select.click()
  const dropdown = page.locator('.el-select-dropdown:visible')
  await expect(dropdown.getByText(root.name, { exact: true })).toBeVisible()
  const rootNode = dropdown.locator('.el-tree-node').filter({ has: page.getByText(root.name, { exact: true }) }).first()
  await rootNode.locator('> .el-tree-node__content .el-tree-node__expand-icon').click()
  await expect(dropdown.getByText(child.name, { exact: true })).toBeVisible()
  const childNode = dropdown.locator('.el-tree-node').filter({ has: page.getByText(child.name, { exact: true }) }).last()
  await expect(childNode).toHaveAttribute('aria-disabled', 'true')
  await childNode.locator('> .el-tree-node__content .el-tree-node__expand-icon').click()
  await expect(dropdown.getByText(leaf.name, { exact: true })).toBeVisible()
  const leafNode = dropdown.locator('.el-tree-node').filter({ has: page.getByText(leaf.name, { exact: true }) }).last()
  await expect(leafNode).toHaveAttribute('aria-disabled', 'true')
  const searched = page.waitForResponse(r => r.url().includes('/organization-options?') && r.url().includes('keyword='))
  await select.locator('input').fill(leaf.name)
  await searched
  await expect(dropdown.getByText(leaf.name, { exact: true })).toBeVisible()
  await expect(dropdown.getByText(root.name, { exact: true })).toBeVisible()
  await expect(dropdown.getByText(child.name, { exact: true })).toBeVisible()
  await page.screenshot({ path: info.outputPath('tree-select.png'), fullPage: true })
  const reset = page.waitForResponse(r => r.url().includes('/organization-options?') && r.url().includes('parentId=ROOT'))
  await select.locator('input').fill('')
  await reset
  await expect(dropdown.getByText(root.name, { exact: true })).toBeVisible()
  await expect(page.locator('.field-error')).toHaveCount(0)
  expect(errors).toEqual([])
})

