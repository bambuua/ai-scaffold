import { readFile, readdir, realpath, writeFile } from 'node:fs/promises'
import { resolve, dirname, sep } from 'node:path'
import { fileURLToPath } from 'node:url'
import { createHash } from 'node:crypto'

/** 收集模块元数据；输出仅为制品，不是第二份人工登记。 */
export async function collectPages(featureRoot) {
  const pages = [], keys = new Set(), paths = new Set(), actions = new Set()
  for (const module of (await readdir(featureRoot, { withFileTypes: true })).filter(x => x.isDirectory()).sort((a,b) => a.name.localeCompare(b.name))) {
    const directory = resolve(featureRoot, module.name)
    let metadata
    try { metadata = await readFile(resolve(directory, 'page.meta.json'), 'utf8') }
    catch (error) { if (error.code === 'ENOENT') continue; throw error }
    const definitions = JSON.parse(metadata)
    if (!Array.isArray(definitions)) throw new Error('模块页面元信息必须是数组')
    for (const page of definitions) {
      if (!/^[a-z][a-z0-9._-]{0,63}$/.test(page.pageKey) || keys.has(page.pageKey)
        || page.path !== '#' + page.pageKey || paths.has(page.path)
        || typeof page.name !== 'string' || !page.name.trim() || page.name.length > 64
        || typeof page.description !== 'string' || page.description.length > 500
        || !/^[a-z][a-z0-9._-]{0,95}$/.test(page.readPermission)
        || typeof page.component !== 'string' || page.component.length > 256
        || !/^pages\/[A-Za-z0-9_/-]+Page\.vue$/.test(page.component) || !Array.isArray(page.actions))
        throw new Error('页面元信息无效或重复：' + page.pageKey)
      const component = await realpath(resolve(directory, page.component))
      if (!component.startsWith((await realpath(directory)) + sep)) throw new Error('页面组件越出业务模块')
      for (const action of page.actions) {
        if (!/^[a-z][a-z0-9._-]{0,95}$/.test(action.actionKey) || actions.has(action.actionKey)
          || typeof action.name !== 'string' || !action.name.trim() || action.name.length > 64
          || !/^[a-z][a-z0-9._-]{0,95}$/.test(action.permissionCode)) throw new Error('按钮声明无效或重复')
        actions.add(action.actionKey)
      }
      keys.add(page.pageKey); paths.add(page.path)
      pages.push({ pageKey: page.pageKey, name: page.name, path: page.path, permissionCode: page.readPermission,
        description: page.description, module: module.name, actions: page.actions })
    }
  }
  if (pages.length > 1000 || actions.size > 1000) throw new Error('页面或按钮超过当前目录容量')
  return pages.sort((a,b) => a.pageKey.localeCompare(b.pageKey))
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const frontend = resolve(dirname(fileURLToPath(import.meta.url)), '..')
  const pages = await collectPages(resolve(frontend, 'src/features'))
  const content=JSON.stringify(pages, null, 2) + '\n'
  await writeFile(resolve(frontend, '../catalog/pages.generated.json'), content)
  await writeFile(resolve(frontend, '../catalog/pages.version.generated.json'),JSON.stringify({pageDigest:createHash('sha256').update(content).digest('hex')})+'\n')
  console.log(`已从业务模块登记 ${pages.length} 个真实页面，组件映射由Vite构建`)
}
