import { test, expect } from '@playwright/test'

// 此文件只访问独立前端验证服务；全部API拦截，不向用户预览提交申请或修改策略。
test.use({ channel: 'chrome', viewport: { width: 1280, height: 1000 }, actionTimeout: 10000 })
test.skip(process.env.REGISTRATION_BROWSER_TEST !== 'true', '需显式启用独立前端验证服务')
const base = 'http://127.0.0.1:5173'

test('必填标记、字段说明及非法输入有明确提示且不提交', async ({ page }) => {
  let submissions = 0
  await page.route('**/api/v1/**', async (route) => {
    const path = new URL(route.request().url()).pathname
    if (path === '/api/v1/registration-applications') submissions++
    const data =
      path === '/api/v1/session'
        ? { authenticated: false }
        : path === '/api/v1/auth/options'
          ? { registrationMode: 'APPROVAL', sso: { enabled: false } }
          : { token: 'fixture-csrf', headerName: 'X-CSRF-TOKEN' }
    await route.fulfill({ json: { code: 'SUCCESS', data } })
  })
  await page.goto(base)
  await page.getByRole('button', { name: '申请账号', exact: true }).click()
  await expect(page.getByRole('button', { name: '提交申请', exact: true })).toBeEnabled()
  await expect(page.locator('.registration-form .el-form-item.is-required')).toHaveCount(4)
  await expect(page.getByText(/4[—–至]64位/)).toBeVisible()
  await expect(page.getByPlaceholder('例如：zhangsan.01')).toBeVisible()
  await page.getByRole('button', { name: '提交申请', exact: true }).click()
  for (const message of ['请输入账号', '请输入姓名', '请输入联系邮箱', '请填写申请说明'])
    await expect(page.getByText(message, { exact: true })).toBeVisible()
  expect(submissions).toBe(0)
  await page.getByRole('textbox', { name: '*账号', exact: true }).fill('1中文')
  await page.getByRole('textbox', { name: '*姓名', exact: true }).fill('   ')
  await page.getByRole('textbox', { name: '*联系邮箱', exact: true }).fill('not-an-email')
  await page.getByRole('textbox', { name: '*申请说明', exact: true }).fill('   ')
  await page.getByRole('button', { name: '提交申请', exact: true }).click()
  await expect(page.locator('.registration-form .el-form-item__error').first()).toContainText(
    '英文字母开头',
  )
  await expect(
    page.getByText('请输入有效的联系邮箱，例如 name@company.com', { exact: true }),
  ).toBeVisible()
  expect(submissions).toBe(0)
})

test('字段错误可修改重试，服务端错误定位到字段，成功前规范化账号', async ({ page }) => {
  const payloads: Record<string, string>[] = []
  await page.route('**/api/v1/**', async (route) => {
    const path = new URL(route.request().url()).pathname
    if (path === '/api/v1/registration-applications') {
      payloads.push(route.request().postDataJSON())
      await route.fulfill(
        payloads.length === 1
          ? {
              status: 400,
              json: {
                code: 'VALIDATION_ERROR',
                message: '请检查表单字段',
                details: { fields: { email: '该联系邮箱无法接收通知，请核对后重试' } },
              },
            }
          : { status: 202, json: { code: 'SUCCESS', data: { message: '申请已接收' } } },
      )
      return
    }
    await route.fulfill({
      json: {
        code: 'SUCCESS',
        data:
          path === '/api/v1/session'
            ? { authenticated: false }
            : path === '/api/v1/auth/options'
              ? { registrationMode: 'APPROVAL', sso: { enabled: false } }
              : { token: 'fixture-csrf', headerName: 'X-CSRF-TOKEN' },
      },
    })
  })
  await page.goto(base)
  await page.getByRole('button', { name: '申请账号', exact: true }).click()
  await page.getByRole('textbox', { name: '*账号', exact: true }).fill('  ZhangSan.01  ')
  await page.getByRole('textbox', { name: '*姓名', exact: true }).fill(' 张三 ')
  await page.getByRole('textbox', { name: '*联系邮箱', exact: true }).fill('name@company.com')
  await page.getByRole('textbox', { name: '*申请说明', exact: true }).fill(' 申请研发平台账号 ')
  await page.getByRole('button', { name: '提交申请', exact: true }).click()
  await expect(
    page.getByText('该联系邮箱无法接收通知，请核对后重试', { exact: true }),
  ).toBeVisible()
  await expect(page.getByRole('textbox', { name: '*姓名', exact: true })).toHaveValue(' 张三 ')
  await page.getByRole('textbox', { name: '*联系邮箱', exact: true }).fill('updated@company.com')
  await page.getByRole('button', { name: '提交申请', exact: true }).click()
  await expect(page.getByText('申请已接收', { exact: true })).toBeVisible()
  expect(payloads).toHaveLength(2)
  expect(payloads[1]).toEqual({
    username: 'zhangsan.01',
    displayName: '张三',
    email: 'updated@company.com',
    description: '申请研发平台账号',
  })
})

