import { test, expect, type Page, type APIRequestContext } from '@playwright/test'

// 只操作独立8081/f04_rbac_ui_test，不能改为用户8080。
test.use({channel:'chrome',viewport:{width:1600,height:1100},actionTimeout:15000})
test.skip(process.env.F04_BROWSER_TEST!=='true','需启用F04专用浏览器验证服务')
test.setTimeout(180000)
const base='http://127.0.0.1:8081', adminPassword='F04.integration.password!'

async function command(api:APIRequestContext,path:string,data:unknown,method='POST',etag?:number){
 const csrf=(await(await api.get(base+'/api/v1/session/csrf')).json()).data
 const response=await api.fetch(base+path,{method,headers:{[csrf.headerName]:csrf.token,...(etag?{'If-Match':`"${etag}"`}:{})},data})
 expect(response.ok(),`${method} ${path} 返回 ${response.status()}`).toBeTruthy()
 return response.status()===204?undefined:(await response.json()).data
}
async function login(page:Page,username:string,password:string,bootstrap=false){
 await page.goto(base)
 if(bootstrap)await page.getByText('引导管理员',{exact:true}).click()
 await page.getByRole('textbox',{name:'账号',exact:true}).fill(username)
 await page.locator('input[type=password]').fill(password)
 await page.getByRole('button',{name:'登录',exact:true}).click()
 await expect(page.getByRole('link',{name:'个人账户',exact:true})).toBeVisible()
}
async function confirm(page:Page){const dialog=page.getByRole('dialog',{name:'确认管理员身份',exact:true});await dialog.locator('input[type=password]').fill(adminPassword);await dialog.getByRole('button',{name:'验证身份',exact:true}).click();await expect(dialog).toBeHidden()}

test('角色菜单动作配置、成员授予、双设备撤权及管理员专用边界',async({page,browser})=>{
 const pageErrors:string[]=[];page.on('pageerror',e=>pageErrors.push(e.message))
 await login(page,'f04admin',adminPassword,true)
 const suffix=Date.now().toString(), username='rbac.browser.'+suffix,roleName='F04UI角色'+suffix,roleCode='verify.role'+suffix
 const org=await command(page.request,'/api/v1/institutions',{code:'F04UI'+suffix,name:'F04浏览器机构'+suffix,typeCode:'BRANCH',sortOrder:0})
 const user=await command(page.request,'/api/v1/users',{username,displayName:'F04权限用户',institutionId:org.id})
 const state=(await(await page.request.get(base+`/api/v1/users/${user.id}/authentication`)).json()).data
 const ticket=await command(page.request,`/api/v1/users/${user.id}/password-tickets`,{version:state.version,purpose:'INITIAL_PASSWORD',reason:'独立功能验证建立密码'})
 const token=new URL(ticket.setupUrl).hash.split('token=')[1],password='F04.browser.user.password.2026!'
 const anonymous=await browser.newContext();await command(anonymous.request,'/api/v1/auth/password-tickets/consume',{token,newPassword:password,confirmPassword:password});await anonymous.close()
 await page.getByRole('link',{name:'角色权限',exact:true}).click()
 await expect(page.getByRole('heading',{name:'角色与权限',exact:true})).toBeVisible()
 await page.getByRole('button',{name:'新增角色',exact:true}).click()
 const form=page.getByRole('dialog',{name:'新增角色',exact:true})
 await form.getByRole('button',{name:'保存角色',exact:true}).click()
 await expect(form.getByText('请输入角色名称',{exact:true})).toBeVisible()
 await form.getByPlaceholder('例如：project.viewer').fill(roleCode)
 await form.getByPlaceholder('请输入便于业务识别的角色名称').fill(roleName)
 await form.getByRole('button',{name:'保存角色',exact:true}).click();await confirm(page);await expect(form).toBeHidden()
 await page.getByPlaceholder('搜索角色').fill(roleCode);await page.getByRole('button',{name:'查询角色',exact:true}).click()
 await page.getByRole('row').filter({hasText:roleCode}).getByRole('button',{name:'详情与授权',exact:true}).click()
 const detail=page.getByRole('dialog',{name:`${roleName}（${roleCode}）`,exact:true})
 await detail.locator('label.el-checkbox').filter({hasText:'显示在导航中'}).click()
 await expect(detail.locator('label.el-checkbox').filter({hasText:'角色权限：查看'}).locator('input')).toBeChecked()
 await detail.getByPlaceholder('请填写2—200字，说明授予或撤销的业务依据').fill('仅授予角色配置读取和对应页面')
 await page.screenshot({path:'../../.codex-local/preview/f04v2-role-authorization.png',fullPage:true,animations:'disabled'})
 await detail.getByRole('button',{name:'预览授权差异',exact:true}).click()
 const preview=page.getByRole('dialog',{name:'确认功能授权差异',exact:true})
 await expect(preview.getByText(/新增业务操作：.*查看/)).toBeVisible()
 await preview.getByRole('button',{name:'确认身份并保存授权'}).click();await confirm(page);await expect(preview).toBeHidden()
 await detail.getByRole('tab',{name:'成员',exact:true}).click()
 await detail.getByRole('button',{name:'新增成员',exact:true}).click()
 const add=page.getByRole('dialog',{name:'新增角色成员',exact:true})
 await add.getByPlaceholder('搜索有效用户').fill(username);await add.getByRole('button',{name:'查询候选',exact:true}).click()
 await add.getByRole('row').filter({hasText:username}).locator('label.el-checkbox').click()
 await add.getByPlaceholder('请填写2—200字操作原因').fill('明确新增只读角色成员')
 await add.getByRole('button',{name:'确认身份并提交成员变更'}).click();await confirm(page);await expect(add).toBeHidden()
 await expect(detail.getByRole('row').filter({hasText:username})).toBeVisible()
 await expect(detail.getByRole('row').filter({hasText:username}).getByText(org.name,{exact:true})).toBeVisible()
 const first=await browser.newContext(), second=await browser.newContext(),one=await first.newPage(),two=await second.newPage()
 await login(one,username,password);await login(two,username,password)
 await one.getByRole('link',{name:'角色权限',exact:true}).click();await expect(one.getByRole('heading',{name:'角色与权限'})).toBeVisible()
 await expect(one.getByRole('button',{name:'新增角色',exact:true})).toHaveCount(0)
 expect((await one.request.post(base+'/api/v1/roles',{data:{code:'not.allowed',name:'越权'}})).status()).toBe(403)
 await detail.getByRole('row').filter({hasText:username}).getByRole('button',{name:'撤销成员',exact:true}).click()
 const remove=page.getByRole('dialog',{name:'撤销角色成员',exact:true});await remove.getByPlaceholder('请填写2—200字操作原因').fill('双设备撤权功能验证');await remove.getByRole('button',{name:'确认身份并提交成员变更'}).click();await confirm(page);await expect(remove).toBeHidden()
 expect((await one.request.get(base+'/api/v1/roles')).status()).toBe(403)
 expect((await two.request.get(base+'/api/v1/roles')).status()).toBe(403)
 expect((await(await one.request.get(base+'/api/v1/session')).json()).data.authenticated).toBe(true)
 await first.close();await second.close()
 await page.screenshot({path:'../../.codex-local/preview/f04-role-permissions.png',fullPage:true})
 expect(pageErrors).toEqual([])
})


test('隐藏真实业务按钮只改变展示，不能伪装为服务端撤权',async({page})=>{
 await login(page,'f04admin',adminPassword,true)
 const result=(await(await page.request.get(base+'/api/v1/menu-nodes?searchMode=GLOBAL&keyword=user.create&pageSize=100')).json()).data
 const node=result.items.find((n:{actionKey:string})=>n.actionKey==='user.create')
 expect(node).toBeTruthy()
 await page.getByRole('link',{name:'用户管理',exact:true}).click()
 await expect(page.getByRole('button',{name:'新建用户',exact:true})).toBeVisible()
 try {
  await command(page.request,`/api/v1/menu-nodes/${node.id}`,{name:node.name,iconKey:null,sortOrder:node.sortOrder,hidden:true,description:node.description},'PUT',node.version)
  await page.reload()
  await expect(page.getByRole('button',{name:'新建用户',exact:true})).toBeHidden()
  const suffix=Date.now().toString()
  const org=await command(page.request,'/api/v1/institutions',{code:'F04VIS'+suffix,name:'F04按钮验证机构'+suffix,typeCode:'BRANCH',sortOrder:0})
  const user=await command(page.request,'/api/v1/users',{username:'visible.test.'+suffix,displayName:'按钮隐藏不替代撤权',institutionId:org.id})
  expect(user.id).toBeTruthy()
 } finally {
  const latest=(await(await page.request.get(base+`/api/v1/menu-nodes/${node.id}`)).json()).data
  await command(page.request,`/api/v1/menu-nodes/${node.id}`,{name:latest.name,iconKey:null,sortOrder:latest.sortOrder,hidden:false,description:latest.description},'PUT',latest.version)
 }
 await page.reload()
 await expect(page.getByRole('button',{name:'新建用户',exact:true})).toBeVisible()
})

test('自动目录可追溯、页面按钮集中维护，接口安全规则保持只读',async({page})=>{
 const errors:string[]=[];page.on('pageerror',e=>errors.push(e.message))
 await login(page,'f04admin',adminPassword,true)
 await page.getByRole('link',{name:'菜单维护',exact:true}).click()
 await page.getByRole('tab',{name:'已发布功能',exact:true}).click()
 const userRow=page.getByRole('row').filter({hasText:'用户管理'})
 await expect(userRow.getByText('已发布',{exact:true})).toBeVisible()
 await expect(page.getByRole('button',{name:'新增接口',exact:true})).toHaveCount(0)
 await page.screenshot({path:'../../.codex-local/preview/f04v2-functions.png',fullPage:true})
 await page.getByRole('tab',{name:'接口目录',exact:true}).click()
 await page.getByPlaceholder('搜索接口路径或操作名称').fill('/api/v1/users')
 await page.getByRole('button',{name:'查询',exact:true}).click()
 await expect(page.getByRole('row').filter({hasText:'/api/v1/users'}).first()).toBeVisible()
 const result=await page.request.get(base+'/api/v1/api-catalog?accessKind=PUBLIC&pageSize=100')
 expect(result.ok()).toBeTruthy();expect((await result.json()).data.items.every((r:{binding:{kind:string},operation:unknown})=>r.binding.kind==='PUBLIC'&&r.operation===null)).toBe(true)
 await page.screenshot({path:'../../.codex-local/preview/f04v2-apis.png',fullPage:true})
 await page.getByRole('tab',{name:'已发布功能',exact:true}).click()
 await userRow.getByRole('button',{name:'定位现有菜单',exact:true}).click()
 const menuRow=page.getByRole('row').filter({hasText:'用户管理'})
 await menuRow.getByRole('button',{name:'操作展示',exact:true}).click()
 const drawer=page.getByRole('dialog',{name:'页面操作展示',exact:true})
 const button=drawer.getByRole('row').filter({hasText:'user.create'})
 await expect(button).toBeVisible()
 await button.getByRole('button',{name:'隐藏',exact:true}).click()
 const dialog=page.getByRole('dialog',{name:'确认操作展示调整',exact:true})
 await dialog.getByRole('button',{name:'确认调整',exact:true}).click()
 await expect(dialog.getByText('请填写2—200字的变更原因',{exact:true})).toBeVisible()
 await dialog.getByPlaceholder('请填写2—200字的变更原因').fill('集中维护按钮展示功能验证')
 await dialog.getByRole('button',{name:'确认调整',exact:true}).click();await expect(dialog).toBeHidden()
 await expect(button.getByText('已隐藏',{exact:true})).toBeVisible()
 await button.getByRole('button',{name:'显示',exact:true}).click()
 await dialog.getByPlaceholder('请填写2—200字的变更原因').fill('验证完成恢复按钮展示')
 await dialog.getByRole('button',{name:'确认调整',exact:true}).click();await expect(dialog).toBeHidden()
 await expect(button.getByText('允许展示',{exact:true})).toBeVisible()
 await page.screenshot({path:'../../.codex-local/preview/f04v2-action-presentation.png',fullPage:true})
 expect(errors).toEqual([])
})









