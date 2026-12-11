import { expect, test } from '@playwright/test'

test.use({ channel: 'chrome' })
test.skip(process.env.F07_BROWSER_TEST !== 'true', '仅连接 8092 隔离环境')

const base = 'http://127.0.0.1:8092/'

test('旧书签登录后进入目标页，前进后退和刷新继续可用', async ({ page }) => {
  await page.goto(base + '#system-dictionaries')
  await page.getByText('引导管理员', { exact: true }).click()
  await page.getByRole('textbox', { name: '账号', exact: true }).fill('f07admin')
  await page.locator('input[type=password]').fill('F07.integration.password!')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  const dictionary = page.getByRole('heading', { name: '数据字典', level: 1 })
  await expect(dictionary).toBeVisible()
  await expect(page).toHaveURL(/#\/system-dictionaries$/)
  await expect(page.getByRole('button', { name: '系统管理', exact: true })).toHaveAttribute(
    'aria-expanded',
    'true',
  )
  await page.getByRole('link', { name: '组织管理', exact: true }).click()
  const organization = page.getByRole('heading', { name: '组织管理', level: 1 })
  await expect(organization).toBeVisible()
  await page.goBack()
  await expect(dictionary).toBeVisible()
  await page.goForward()
  await page.reload()
  await expect(organization).toBeVisible()
  await page.goto(base + '#/invalid-preview-route')
  await expect(page.getByText('页面未随当前版本发布')).toBeVisible()
})

test('旧密码票据链接进入设置页并清除地址中的票据', async ({ page }) => {
  await page.goto(base + '#set-password?token=isolated-verification-placeholder')
  await expect(page.getByRole('heading', { name: '设置账户密码' })).toBeVisible()
  await expect(page).not.toHaveURL(/token=/)
})

test('旧企业认证回跳显示错误并清除查询参数', async ({ page }) => {
  await page.goto(base + '#login?error=oidc')
  await expect(page.getByText(/企业登录未完成/)).toBeVisible()
  await expect(page).toHaveURL(/#\/login$/)
})
