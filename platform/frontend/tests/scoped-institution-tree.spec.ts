import { expect, test } from '@playwright/test'

test.use({ channel: 'chrome', viewport: { width: 1600, height: 1100 } })
test.skip(process.env.F06_BROWSER_TEST !== 'true', '仅连接8081隔离预览')

test('范围内机构按可见父节点组成树', async ({ page }) => {
  // 固定普通账号收到的范围列表，覆盖不可见父节点、可见子节点和裁剪后的子节点计数。
  await page.route('**/api/v1/me/permissions', async (route) => {
    const response = await route.fetch()
    const envelope = await response.json()
    if (envelope.data) envelope.data.bootstrap = false
    await route.fulfill({ response, json: envelope })
  })
  await page.route(/\/api\/v1\/institutions\?/, async (route) => {
    const records = [
      { id: 'parent', parentId: 'hidden-ancestor', name: '范围内机构', code: 'VISIBLE', kind: 'INSTITUTION', status: 'ACTIVE', childCount: 0, path: ['parent'] },
      { id: 'child', parentId: 'parent', name: '范围内下级机构', code: 'VISIBLE_CHILD', kind: 'INSTITUTION', status: 'ACTIVE', childCount: 0, path: ['child'] },
    ]
    await route.fulfill({ json: { code: 'SUCCESS', data: { items: records, total: 2, pageNum: 1, pageSize: 100 } } })
  })
  await page.goto('http://127.0.0.1:8081/#organization')
  await page.getByText('引导管理员', { exact: true }).click()
  await page.getByRole('textbox', { name: '账号', exact: true }).fill('f06admin')
  await page.locator('input[type=password]').fill('F06.integration.password!')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  const tree = page.getByRole('tree').first()
  const parent = tree.getByRole('treeitem', { name: '范围内机构', exact: true })
  await expect(parent).toBeVisible()
  await parent.locator('.el-tree-node__expand-icon').first().click()
  await expect(tree.getByText('范围内下级机构', { exact: true })).toBeVisible()
  await expect(tree.getByRole('treeitem')).toHaveCount(2)
})
