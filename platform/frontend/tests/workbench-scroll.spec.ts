import { expect, test } from '@playwright/test'

test.use({ channel: 'chrome', viewport: { width: 375, height: 620 }, reducedMotion: 'reduce' })
test.skip(process.env.WORKBENCH_SCROLL_TEST !== 'true', '仅连接工作台隔离环境')

test('窄屏表格在内部横滑，长抽屉在内部纵滑', async ({ page }) => {
  await page.goto('http://127.0.0.1:' + (process.env.WORKBENCH_TEST_PORT || 8120) + '/#users')
  await page.getByText('引导管理员', { exact: true }).click()
  await page.getByRole('textbox', { name: '账号', exact: true }).fill('f08admin')
  await page.locator('input[type=password]').fill('F08.integration.password!')
  await page.getByRole('button', { name: '登录', exact: true }).click()

  const table = page.locator('main .el-table').first()
  const actionColumn = table.locator('thead .el-table-fixed-column--right').first()
  await expect(actionColumn).toHaveCSS('position', 'static')
  const main = page.locator('.reference-content')
  await table.locator('.el-table__body-wrapper .el-scrollbar__wrap').evaluate((node) => {
    node.scrollLeft = 300
  })
  await expect.poll(() => main.evaluate((node) => node.scrollLeft)).toBe(0)

  await page.getByRole('button', { name: '新建用户' }).click()
  const dialog = page.getByRole('dialog', { name: '新建用户' })
  const frame = dialog
  const header = dialog.locator('.el-drawer__header')
  const body = dialog.locator('.el-drawer__body')
  await expect
    .poll(async () => {
      const rect = await frame.boundingBox()
      return (
        !!rect &&
        rect.x >= 0 &&
        rect.y >= 0 &&
        rect.x + rect.width <= 375 &&
        rect.y + rect.height <= 620
      )
    })
    .toBe(true)
  const headerBefore = await header.boundingBox()
  await body.evaluate((node) => {
    node.scrollTop = node.scrollHeight
  })
  await expect.poll(() => body.evaluate((node) => node.scrollTop)).toBeGreaterThan(0)
  expect(await header.boundingBox()).toEqual(headerBefore)
  await page.keyboard.press('Escape')
  await expect(dialog).toBeHidden()
})

test('桌面打开检查器后组织分页仍在列表面板内', async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 760 })
  await page.goto('http://127.0.0.1:' + (process.env.WORKBENCH_TEST_PORT || 8120) + '/#organization')
  await page.getByText('引导管理员', { exact: true }).click()
  await page.getByRole('textbox', { name: '账号', exact: true }).fill('f08admin')
  await page.locator('input[type=password]').fill('F08.integration.password!')
  await page.getByRole('button', { name: '登录', exact: true }).click()

  await page.locator('main .el-table .name-button').first().click()
  await expect(page.getByRole('complementary', { name: '对象检查器' })).toBeVisible()
  const panel = page.locator('.directory-main')
  const pagination = panel.locator('.el-pagination')
  await pagination.getByText('20条/页', { exact: true }).click()
  await page.getByRole('option', { name: '50条/页' }).click()
  const limit = page.getByRole('separator', { name: '检查器宽度' })
  for (let press = 0; press < 8; press += 1) await limit.press('ArrowLeft')
  const main = page.locator('.reference-content')
  await main.evaluate((node) => {
    node.scrollTop = node.scrollHeight
  })
  const bounds = await panel.boundingBox()
  expect(bounds).not.toBeNull()
  for (const control of await pagination.locator(':scope > *').all()) {
    if (!(await control.isVisible())) continue
    const rect = await control.boundingBox()
    expect(rect?.x ?? 0).toBeGreaterThanOrEqual(bounds!.x)
    expect((rect?.x ?? 0) + (rect?.width ?? 0)).toBeLessThanOrEqual(bounds!.x + bounds!.width)
  }
  expect(
    await main.evaluate((node) => [node.scrollLeft, node.scrollWidth - node.clientWidth]),
  ).toEqual([0, 0])
})

