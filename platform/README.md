# 重建项目

全新实现位于backend和frontend；F01已具备组织管理用例、管理界面和验证用例，仍处于实施及验收阶段，不能视为生产交付。

## 当前分页协议

机构、部门列表及组织候选使用pageNum/pageSize，返回data.items、data.total、data.pageNum、data.pageSize。数据库通过MyBatis-Plus分页插件执行COUNT及LIMIT/OFFSET；不使用游标。详情参见公共基线17之04。

## 日志位置

在backend目录启动时，默认生成logs/application.log和logs/error.log。使用PLATFORM_LOG_PATH调整目录；生产需持久挂载并限制访问。控制台和文件均使用UTF-8，包含关联标识。请求记录方法、路径、状态和耗时；组织成功日志只在事务提交后产生，失败记录稳定原因码。内部故障记录有界类型和调用帧，剔除可能含敏感数据的异常消息。默认不打印SQL参数或请求正文。

常规日志按天/20MB滚动，保留14天、归档总量上限1GB；错误日志保留30天、归档总量上限1GB。配置在backend/src/main/resources/logback-spring.xml。业务审计仍存储数据库，与运行日志分工。

## 本次验证

后端在backend执行mvn clean test；显式设置F01_MYSQL_TEST=true才运行真实MySQL用例。该测试固定使用本地43316端口的专用f01_verification_test库，会清理测试业务表，严禁复用业务数据。数据库及账号要求见OrganizationIntegrationTest，不将测试账号用于生产。

前端在frontend执行npm run lint、npm run format:check及npm run build。浏览器用例执行npm run test:e2e，需显式设置F01_BROWSER_TEST=true、F01_BROWSER_PASSWORD为专用测试账号密码；预先启动连接专用f01_verification_test库的独立验证后端8081（页面已包含在构建产物中），并安装Chrome。用例创建唯一前缀的测试机构，验证真实登录、25条总数、第二页、切换每页条数和跳页；测试数据由下一次后端集成测试重置。

详细证据见AI智能研发平台/05-技术详细设计/F01-分页与日志整改验证.md。依赖支持周期、其他功能及生产交付限制仍按工程标准和功能台账管理。

## 当前依赖及启动

Java21、Spring Boot4.1.3、MyBatis-Plus3.5.18（Boot4 starter）、Jackson3、Flyway11.20.2、MySQL8.4。升级兼容性及来源见框架迁移记录。

在backend设置PLATFORM_DATABASE_URL、PLATFORM_DATABASE_USERNAME、PLATFORM_DATABASE_PASSWORD。首次启动还须提供PLATFORM_BOOTSTRAP_USERNAME和至少12字符的PLATFORM_BOOTSTRAP_PASSWORD；已有账号不会被环境变量覆盖。只在专用验证库使用测试账号。

先在frontend执行npm ci及npm run build，再在backend执行mvn verify，使用java -jar target/platform-0.1.0-SNAPSHOT.jar启动，默认8080端口；JAR已包含管理页面。开发调试可分别启动后端与frontend的npm run dev。实际生产部署的TLS、秘密管理、备份恢复及容量验收须按项目标准完成。

存活与就绪检查为/actuator/health/liveness和/actuator/health/readiness，保持Actuator标准JSON，不包装成业务响应；就绪检查包括数据库，健康详情不公开，未开放env/config等管理端点。业务接口仍使用统一响应。

浏览器验证可设置F01_BROWSER_URL=http://127.0.0.1:8081，直接测试JAR内的正式页面，不需前端开发服务器。当前3条用例覆盖机构表单、编辑、启停原因审计、部门表单、筛选分页、导出及退出，以及树形选择逐层加载、回显、祖先路径搜索、自身/后代禁选和清空恢复。测试入口只允许8081，禁止对8080用户预览运行写入式用例。

审计统一由shared.audit.AuditTrail处理，存储为sys_audit_log；各功能不得另建审计表或复制存取、脱敏和提交日志逻辑。成功审计随业务事务提交，失败走公共独立事务入口。当前验证见《公共审计统一设计与F01接入》，包含28项后端检查和2条JAR页面流程。

当前8080预览进程使用用户已操作的f01_test库，禁止对此库运行清理式集成测试；现有测试固定URL及清理保护已改为f01_verification_test，中文搜索及子树查询回归使用f01_keyword_test。用户预览数据保留。


## F02 用户管理与功能验证

用户页面为http://127.0.0.1:8080/#users，当前新建普通用户只有业务账号，没有登录凭据；认证功能由后续F03接入。V7在保留既有组织数据的基础上增加用户及归属历史表。

后端功能验证使用独立f02_function_test库，F02_MYSQL_TEST=true执行mvn test -Dtest=UserFunctionTest,ArchitectureTest。浏览器user-management.spec.ts固定8081；服务必须连接f02_function_test，设置F02_BROWSER_TEST=true和专用F01_BROWSER_PASSWORD后执行npx playwright test tests/user-management.spec.ts --workers=1。不得将这些测试指向8080/f01_test用户预览。

F02实施与功能验收证据见AI智能研发平台/05-技术详细设计/F02-实施与功能验收记录.md。专项及全平台回归按用户要求统一后置，未执行项不记为通过。


## F03 认证、注册和在线会话（当前状态）

F03已实施，覆盖上文F02“暂不可登录”的历史说明。已有管理员在登录页选择“引导管理员”，保持原密码；普通用户在用户详情“账户认证”发放一次性链接后建立密码，或由管理员显式绑定已配置的企业OIDC身份。普通用户仅个人账户，不获得管理权限。

页面：`/#authentication`注册策略与审核、`/#online`在线用户/会话和强退、`/#account`个人账户。默认DB会话，Redis互斥可选，注册默认关闭。部署变量、许可、存储切换和维护见`config/F03-认证部署与维护.md`与`config/security.env.example`。企业实际IdP尚未接入，默认关闭，不将本地协议夹具视为企业验收。

F03后端独立功能与架构检查39项、完整浏览器流程2条及前端检查构建通过；覆盖边界及后置回归见`AI智能研发平台/05-技术详细设计/F03-实施与功能验收记录.md`（项目根目录）。当前8080保留用户31机构、3部门、1用户及原引导凭据；所有写入式浏览器用例仅使用8081/f03_ui_test。
