-- 接口精确授权独立于菜单展示，首次登记时由应用按原权限点等价迁移。
CREATE TABLE sys_api_resource (
 id CHAR(36) PRIMARY KEY COMMENT '接口稳定ID',
 method VARCHAR(10) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'HTTP方法',
 path VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'MVC路径模板',
 name VARCHAR(200) NOT NULL COMMENT '接口用途',
 permission_code VARCHAR(96) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '代码声明的业务安全边界',
 enabled BOOLEAN NOT NULL COMMENT '是否允许角色调用',
 UNIQUE KEY uk_api_route(method,path)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE TABLE sys_api_catalog_state(id INT PRIMARY KEY COMMENT '单例键',initialized BOOLEAN NOT NULL COMMENT '首次等价迁移是否完成');
INSERT INTO sys_api_catalog_state VALUES(1,FALSE);
CREATE TABLE sys_menu_api(
 menu_id CHAR(36) NOT NULL COMMENT '页面或按钮ID',api_id CHAR(36) NOT NULL COMMENT '关联接口ID',
 PRIMARY KEY(menu_id,api_id),KEY ix_ma_api(api_id,menu_id),
 FOREIGN KEY(menu_id) REFERENCES sys_menu_node(id),FOREIGN KEY(api_id) REFERENCES sys_api_resource(id)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE TABLE sys_role_api(
 role_id CHAR(36) NOT NULL COMMENT '角色ID',api_id CHAR(36) NOT NULL COMMENT '显式授予的接口ID',
 PRIMARY KEY(role_id,api_id),KEY ix_ra_api(api_id,role_id),
 FOREIGN KEY(role_id) REFERENCES sys_role(id),FOREIGN KEY(api_id) REFERENCES sys_api_resource(id)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
