import { expect, test, type Page } from '@playwright/test'

test.use({ channel: 'chrome', viewport: { width: 1500, height: 1000 } })
test.skip(process.env.F07_BROWSER_TEST !== 'true', '仅连接 8092 F07 隔离环境')

const base = 'http://127.0.0.1:8092'
async function login(page: Page, route: string) {
  await page.goto(base + '/#' + route)
  await page.getByText('引导管理员', { exact: true }).click()
  await page.getByRole('textbox', { name: '账号', exact: true }).fill('f07admin')
  await page.locator('input[type=password]').fill('F07.integration.password!')
  await page.getByRole('button', { name: '登录', exact: true }).click()
}

test('系统配置保存后立即刷新应用名称，原字典可分页', async ({ page }) => {
  await login(page, 'system-settings')
  await expect(page.getByRole('heading', { name: '系统配置' })).toBeVisible()
  const row = page.getByRole('row').filter({ hasText: '平台显示名称' })
  await row.getByRole('button', { name: '编辑' }).click()
  const dialog = page.getByRole('dialog')
  const name = 'F07 测试 ' + Date.now()
  await dialog.getByRole('textbox', { name: '新值' }).fill(name)
  await dialog.getByRole('textbox', { name: '变更原因' }).fill('隔离功能验收')
  await dialog.getByRole('button', { name: '保存' }).click()
  await expect(page.locator('.brand')).toContainText(name)
  await page.getByRole('link', { name: '数据字典', exact: true }).click()
  await expect(page.getByRole('heading', { name: '数据字典' })).toBeVisible()
  await expect(page.getByRole('cell', { name: '总机构', exact: true })).toBeVisible()
  await page.getByRole('button', { name: '部门类型 DEPARTMENT' }).click()
  await expect(page.getByRole('heading', { name: '部门类型字典项' })).toBeVisible()
  await expect(page.getByRole('cell', { name: '技术部门', exact: true })).toBeVisible()
  await page.getByRole('button', { name: '新增条目' }).click()
  await expect(page.getByRole('dialog')).toContainText('部门类型')
})

test('从通知管理发布后可在个人收件箱显式标记已读', async ({ page }) => {
  await login(page, 'system-notices')
  await page.getByRole('button', { name: '创建草稿' }).click()
  const dialog = page.getByRole('dialog')
  const subject = 'F07 测试通知 ' + Date.now()
  await dialog.getByRole('textbox', { name: '标题' }).fill(subject)
  await dialog.getByRole('textbox', { name: '正文' }).fill('隔离验证正文')
  await dialog.getByRole('button', { name: '保存草稿' }).click()
  const row = page.getByRole('row').filter({ hasText: subject })
  await row.getByRole('button', { name: '发布' }).click()
  await page.getByRole('button', { name: '确认发布' }).click()
  await expect(row).toContainText('已发布')
  await page.getByRole('link', { name: '站内通知', exact: true }).click()
  await row.getByRole('button', { name: '查看' }).click()
  await expect(dialog).toContainText('隔离验证正文')
  await dialog.getByRole('button', { name: '标记已读' }).click()
  await expect(row).toContainText('已读')
  await page.getByRole('link', { name: '通知管理', exact: true }).click()
  await row.getByRole('button', { name: '撤回' }).click()
  const withdrawal = page.getByRole('dialog', { name: '撤回通知' })
  await withdrawal.getByRole('textbox').fill('隔离验收撤回')
  await withdrawal.getByRole('button', { name: '确认撤回' }).click()
  await row.getByRole('button', { name: '删除', exact: true }).click()
  const removal = page.getByRole('dialog', { name: '删除通知' })
  await removal.getByRole('textbox').fill('隔离验收删除')
  await removal.getByRole('button', { name: '删除通知' }).click()
  await expect(row).toHaveCount(0)
})

test('个人上传后可下载并通过弹窗删除', async ({ page }) => {
  await login(page, 'personal-files')
  await page.getByRole('button', { name: '上传文件' }).click()
  const name = 'f07-' + Date.now() + '.txt'
  await page.locator('input[type=file]').setInputFiles({
    name,
    mimeType: 'text/plain',
    buffer: Buffer.from('F07 browser file'),
  })
  await page.getByRole('dialog').getByRole('button', { name: '上传', exact: true }).click()
  const row = page.getByRole('row').filter({ hasText: name })
  await expect(row).toContainText('可用')
  const download = page.waitForEvent('download')
  await row.getByRole('button', { name: '下载' }).click()
  expect((await download).suggestedFilename()).toBe(name)
  await row.getByRole('button', { name: '删除' }).click()
  await page.getByRole('button', { name: '确定' }).click()
  await expect(row).not.toContainText('可用')
})

test('新增并编辑字典类型，保存后保持选中类型', async ({ page }) => {
  await login(page, 'system-dictionaries')
  const typeActions = page.getByRole('group', { name: '字典类型操作' })
  await typeActions.getByRole('button', { name: '新增类型', exact: true }).click()
  const dialog = page.getByRole('dialog')
  await dialog.getByRole('textbox', { name: '类型名称' }).fill('验收自定义类型')
  const typeCode = 'QA_' + Date.now()
  await dialog.getByRole('textbox', { name: '类型编码' }).fill(typeCode)
  await dialog.getByRole('button', { name: '保存' }).click()
  await expect(page.getByRole('heading', { name: '验收自定义类型字典项' })).toBeVisible()
  await typeActions.getByRole('button', { name: '编辑类型' }).click()
  await expect(dialog.getByRole('textbox', { name: '类型编码' })).toHaveAttribute('readonly')
  await dialog.getByRole('textbox', { name: '类型名称' }).fill('验收改名类型')
  await dialog.getByRole('button', { name: '保存' }).click()
  await expect(page.getByRole('heading', { name: '验收改名类型字典项' })).toBeVisible()
  await page.getByRole('button', { name: '新增条目' }).click()
  await dialog.getByRole('textbox', { name: '编码', exact: false }).fill('CUSTOM')
  await dialog.getByRole('textbox', { name: '标签' }).fill('验收自定义条目')
  await dialog.getByRole('textbox', { name: '变更原因' }).fill('隔离字典验收')
  await dialog.getByRole('button', { name: '保存' }).click()
  const item = page.getByRole('row').filter({ hasText: '验收自定义条目' })
  await expect(item).toContainText('未接入统计')
  const deleteType = typeActions.getByRole('button', { name: '删除类型' })
  await deleteType.click()
  await dialog.getByRole('textbox', { name: '删除原因' }).fill('禁止删除非空类型')
  await dialog.getByRole('button', { name: '删除类型' }).click()
  await expect(dialog).toContainText('该类型下仍有字典项')
  await dialog.getByRole('button', { name: '取消' }).click()
  await item.getByRole('button', { name: '删除' }).click()
  await expect(dialog.getByRole('button', { name: '删除条目' })).toBeDisabled()
  await dialog.getByRole('textbox', { name: '删除原因' }).fill('清理测试条目')
  await dialog.getByRole('button', { name: '删除条目' }).click()
  await expect(item).toHaveCount(0)
  await deleteType.click()
  await dialog.getByRole('textbox', { name: '删除原因' }).fill('清理空类型')
  await dialog.getByRole('button', { name: '删除类型' }).click()
  await expect(dialog).toHaveCount(0)
  await expect(page.getByRole('heading', { name: '验收改名类型字典项' })).toHaveCount(0)
  // 列表隐藏机器标识，仍能按对象追溯同一条字典记录。
  await page.goto(base + '/#/audit-logs')
  await page.getByRole('textbox', { name: '目标对象' }).fill(typeCode + ':CUSTOM')
  const filtered = page.waitForResponse(
    (r) => new URL(r.url()).searchParams.get('objectId') === typeCode + ':CUSTOM',
  )
  await page.getByRole('button', { name: '查询', exact: true }).click()
  expect((await filtered).status()).toBe(200)
  await expect(page.getByRole('columnheader', { name: '对象 ID' })).toHaveCount(0)
  await expect(page.locator('tbody tr:visible')).toHaveCount(2)
  await page
    .getByRole('row')
    .filter({ hasText: '删除字典条目' })
    .getByRole('button', { name: '查看' })
    .click()
  await expect(page.getByRole('dialog', { name: '审计详情' })).toContainText(typeCode + ':CUSTOM')
  await expect(page.getByRole('dialog', { name: '审计详情' })).toContainText('清理测试条目')
})

test('更换品牌图片后登录页可见并能恢复默认', async ({ page, browser }) => {
  await login(page, 'system-settings')
  const png = await page.evaluate(() => {
    const canvas = document.createElement('canvas')
    canvas.width = 32
    canvas.height = 16
    const ctx = canvas.getContext('2d')!
    ctx.fillStyle = '#27305a'
    ctx.fillRect(0, 0, 32, 16)
    return canvas.toDataURL('image/png').split(',')[1]
  })
  const dialog = page.getByRole('dialog')
  const labels = ['系统 Logo', '登录页背景图']
  for (const label of labels) {
    const row = page.getByRole('row').filter({ hasText: label })
    await row.getByRole('button', { name: '更换图片' }).click()
    await dialog.getByLabel('选择品牌图片').setInputFiles({
      name: 'brand.png',
      mimeType: 'image/png',
      buffer: Buffer.from(png, 'base64'),
    })
    await expect(dialog.getByRole('img', { name: '新图片预览' })).toBeVisible()
    await dialog.getByRole('textbox', { name: '变更原因' }).fill('隔离品牌验收')
    await dialog.getByRole('button', { name: '保存' }).click()
    await expect(row.getByRole('img', { name: label })).toBeVisible()
  }
  await expect(page.locator('.brand .brand-symbol img')).toBeVisible()
  const anonymous = await browser.newPage()
  try {
    await anonymous.goto(base)
    await expect(anonymous.locator('.login-shell .brand-symbol img')).toBeVisible()
    await expect(anonymous.locator('.login-brand-background')).toBeVisible()
    await expect
      .poll(() =>
        anonymous
          .locator('.login-brand-background')
          .evaluate((element) => (element as HTMLImageElement).naturalWidth),
      )
      .toBe(32)
    for (const label of labels) {
      const row = page.getByRole('row').filter({ hasText: label })
      await row.getByRole('button', { name: '恢复默认' }).click()
      await dialog.getByRole('textbox', { name: '变更原因' }).fill('隔离验收恢复')
      await dialog.getByRole('button', { name: '保存' }).click()
      await expect(row).toContainText('系统默认')
    }
    await anonymous.reload()
    await expect(anonymous.locator('.login-shell .brand-symbol')).toHaveText('A')
    await expect(anonymous.locator('.login-brand-background')).toHaveCount(0)
  } finally {
    await anonymous.close()
  }
})

test('通知删除受状态保护且长标题不会撑宽弹窗', async ({ page }) => {
  page.setDefaultTimeout(5000)
  await login(page, 'system-notices')
  await page.getByRole('button', { name: '创建草稿' }).waitFor()
  const key = 'N' + Date.now()
  const title = key + 'X'.repeat(103)
  const result = await page.evaluate(async (title) => {
    const csrf = (await (await fetch('/api/v1/session/csrf')).json()).data
    const change = async (path: string, method: string, version?: number, body?: unknown) => {
      const res = await fetch('/api/v1/notices' + path, {
        method,
        headers: {
          'Content-Type': 'application/json',
          [csrf.headerName]: csrf.token,
          ...(version ? { 'If-Match': '"' + version + '"' } : {}),
        },
        body: JSON.stringify(body),
      })
      return { status: res.status, data: (await res.json().catch(() => null))?.data }
    }
    const draft = {
      title,
      body: '隔离通知删除验证',
      bodyFormat: 'TEXT',
      audience: 'ALL',
      users: [],
      fileIds: [],
    }
    const created = await change('', 'POST', undefined, draft)
    const notice = created.data.notice
    const path = '/' + notice.id
    await change(path + '/publish', 'POST', notice.version)
    const live = await change(path, 'DELETE', notice.version + 1, { reason: '禁止直接删除' })
    await change(path + '/withdraw', 'POST', notice.version + 1, { reason: '测试长标题' })
    await change('', 'POST', undefined, { ...draft, title: '草稿' + title })
    const timed = await change('', 'POST', undefined, {
      ...draft,
      title: '限时' + title,
      expiresAt: new Date(Date.now() + 2500).toISOString().slice(0, 19),
    })
    const expiring = timed.data.notice
    await change('/' + expiring.id + '/publish', 'POST', expiring.version)
    return live.status
  }, title)
  expect(result).toBe(409)
  await page.reload()
  for (const prefix of ['已撤回', '草稿', '已过期']) {
    if (prefix === '已过期') {
      await expect
        .poll(
          async () => {
            await page.reload()
            await page.getByRole('button', { name: '创建草稿' }).waitFor()
            return page
              .getByRole('row')
              .filter({ hasText: key })
              .filter({ has: page.getByText(prefix, { exact: true }) })
              .count()
          },
          { timeout: 10000 },
        )
        .toBe(1)
    }
    const row = page
      .getByRole('row')
      .filter({ hasText: key })
      .filter({ has: page.getByText(prefix, { exact: true }) })
    await row.getByRole('button', { name: '删除', exact: true }).click()
    const dialog = page.getByRole('dialog', { name: /删除通知/ })
    await expect(dialog).toBeVisible()
    await expect
      .poll(() =>
        dialog.locator('.el-dialog').evaluate((el) => {
          const rect = el.getBoundingClientRect()
          return (
            rect.width <= 441 &&
            rect.left >= 0 &&
            rect.right <= window.innerWidth &&
            [el, ...el.querySelectorAll('.el-dialog__body,.delete-content,strong')].every(
              (node) => node.scrollWidth <= node.clientWidth + 1,
            )
          )
        }),
      )
      .toBe(true)
    await dialog.getByRole('textbox').fill('隔离删除验证')
    await dialog.getByRole('button', { name: '删除通知' }).click()
    await expect(row).toHaveCount(0)
  }
})

test('内置类型和已被机构引用的字典项受保护', async ({ page }) => {
  await login(page, 'system-dictionaries')
  await page.getByRole('heading', { name: '机构类型字典项' }).waitFor()
  const result = await page.evaluate(async () => {
    const csrf = (await (await fetch('/api/v1/session/csrf')).json()).data
    const headers = { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token }
    const code = 'REF_' + Date.now()
    const create = await fetch('/api/v1/institutions', {
      method: 'POST',
      headers,
      body: JSON.stringify({ code, name: code, typeCode: 'BRANCH', sortOrder: 0 }),
    })
    const remove = async (url: string) =>
      (
        await fetch('/api/v1/' + url, {
          method: 'DELETE',
          headers: { ...headers, 'If-Match': '"1"' },
          body: JSON.stringify({ reason: '引用保护测试' }),
        })
      ).status
    return [
      create.status,
      await remove('dictionary-types/INSTITUTION'),
      await remove('dictionaries/INSTITUTION/items/BRANCH'),
    ]
  })
  expect(result).toEqual([201, 409, 409])
  await page.reload()
  await expect(
    page.getByRole('row').filter({ hasText: 'BRANCH' }).getByRole('button', { name: '删除' }),
  ).toBeDisabled()
})
