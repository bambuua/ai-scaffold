import { expect, test } from '@playwright/test'

test.use({ channel: 'chrome' })
test.skip(process.env.WORKBENCH_TOPBAR_TEST !== 'true', '仅连接 8120 工作台隔离环境')

for (const viewport of [
  { width: 1440, height: 900 },
  { width: 375, height: 850 },
]) {
  test(`顶栏图标在 ${viewport.width}px 下同轴，未读数量不改变中心线`, async ({ page }) => {
    await page.setViewportSize(viewport)
    let unread = 0
    await page.route('**/api/v1/me/notices/unread-count', (route) =>
      route.fulfill({ json: { code: 'SUCCESS', data: { count: unread } } }),
    )
    await page.goto('http://127.0.0.1:8120/#organization')
    await page.getByText('引导管理员', { exact: true }).click()
    await page.getByRole('textbox', { name: '账号', exact: true }).fill('f08admin')
    await page.locator('input[type=password]').fill('F08.integration.password!')
    await page.getByRole('button', { name: '登录', exact: true }).click()
    const topbar = page.locator('.reference-topbar')
    const notification = topbar.getByRole('button', { name: '站内消息', exact: true })
    await expect(notification).toBeVisible()

    async function measure() {
      return topbar.locator('button:visible').evaluateAll((buttons) =>
        buttons.map((button) => {
          const bounds = button.getBoundingClientRect()
          const symbol = button.querySelector('svg, .avatar')?.getBoundingClientRect()
          return {
            center: bounds.y + bounds.height / 2,
            height: bounds.height,
            iconCenter: symbol && symbol.y + symbol.height / 2,
          }
        }),
      )
    }

    const initial = await measure()
    for (const button of initial) {
      expect(button.height).toBe(viewport.width === 375 ? 44 : 36)
      expect(button.center).toBe(initial[0].center)
      if (button.iconCenter !== undefined) expect(button.iconCenter).toBeCloseTo(button.center, 1)
    }

    unread = 105
    await notification.click()
    await expect(topbar.getByRole('button', { name: '站内消息，105 条未读' })).toBeVisible()
    await expect(topbar.getByText('99+', { exact: true })).toBeVisible()
    expect(await measure()).toEqual(initial)
  })
}

