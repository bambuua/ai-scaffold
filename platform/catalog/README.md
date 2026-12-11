# 自动登记制品

当前入口为F04维护方式V2，已于2026-12-06确认实施。这里的JSON由构建产生，不能人工修改后作为新能力发布。

前端模块各自维护`platform/frontend/src/features/<业务模块>/page.meta.json`。运行`npm run build`或`npm run dev`前会自动收集模块声明，校验稳定键、组件存在、相对路径、动作重复和字段范围，生成`pages.generated.json`及`pages.version.generated.json`。前者供前后端同制品使用，后者核对浏览器与后端版本。Vue组件通过Vite固定源码范围加载，新增页面无需修改App的逐页分支。

后端权限定义在各模块的`*Permissions`常量/Contributor中。Controller在真实映射方法旁使用`@ApiAccess`声明中文用途、PUBLIC/SELF/PROTECTED及受保护权限常量；不另抄HTTP方法和URL。实际MVC扫描在启动时生成只读接口目录，缺声明/未知权限/不支持的安全映射拒绝启动。业务用例仍通过ActionGuard校验，接口发现不代替资源授权。

原人工`pages.json`与`permissions.json`已从生产源移除；V1比较夹具保留于`platform/backend/src/test/resources/authorization/v1-pages.json`和`v1-permissions.json`，不参与生产配置。真实扫描交付快照由测试写入本机私有证据目录，不是第二份需要人工维护的文件。

新增功能执行：开发组件与模块声明→实现并声明后端权限/接口→前端生成及构建→后端门禁与功能验证→发布同一制品→管理员在已发布功能中添加菜单→角色明确授权。新页面和新按钮不会给现有自定义角色自动扩权。仅增加Vue文件不会被误认成可授权页面。
