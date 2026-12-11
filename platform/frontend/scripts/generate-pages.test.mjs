import { test } from 'node:test'
import assert from 'node:assert/strict'
import { mkdtemp, mkdir, writeFile, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { collectPages } from './generate-pages.mjs'

// 临时源码夹具与真实项目隔离，证明新增声明会被发现而非法声明失败。
async function fixture(run) {
 const root = await mkdtemp(join(tmpdir(),'f04-catalog-'))
 try { await mkdir(join(root,'example/pages'),{recursive:true});await writeFile(join(root,'example/pages/ExamplePage.vue'),'<template>测试页面</template>');await run(root) }
 finally { await rm(root,{recursive:true,force:true}) }
}
const page={pageKey:'example',name:'示例维护',description:'测试实际页面自动进入目录',path:'#example',component:'pages/ExamplePage.vue',readPermission:'example.read',actions:[]}
test('模块声明自动发现，未登记组件不被误当页面，输出不泄露组件路径',()=>fixture(async root=>{
 assert.deepEqual(await collectPages(root),[])
 await writeFile(join(root,'example/page.meta.json'),JSON.stringify([page]));const result=await collectPages(root)
 assert.equal(result[0].pageKey,'example');assert.equal(result[0].module,'example');assert.equal(result[0].permissionCode,'example.read');assert.equal(result[0].component,undefined)
}))
test('缺失组件拒绝生成',()=>fixture(async root=>{
 await writeFile(join(root,'example/page.meta.json'),JSON.stringify([{...page,component:'pages/MissingPage.vue'}]));await assert.rejects(()=>collectPages(root))
}))
test('重复页面或按钮身份拒绝生成',()=>fixture(async root=>{
 await writeFile(join(root,'example/page.meta.json'),JSON.stringify([page,page]));await assert.rejects(()=>collectPages(root),/无效或重复/)
 await writeFile(join(root,'example/page.meta.json'),JSON.stringify([{...page,actions:[{actionKey:'example.create',name:'新增',permissionCode:'example.create'},{actionKey:'example.create',name:'再次新增',permissionCode:'example.create'}]}]));await assert.rejects(()=>collectPages(root),/重复/)
}))
test('拒绝越界路径、任意URL及缺少业务权限',()=>fixture(async root=>{
 for(const replacement of [{component:'../ExamplePage.vue'},{component:'https://example.invalid/Page.vue'},{readPermission:''},{path:'#other'}]){
  await writeFile(join(root,'example/page.meta.json'),JSON.stringify([{...page,...replacement}]));await assert.rejects(()=>collectPages(root))
 }
}))
