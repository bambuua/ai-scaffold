-- 开放读取须显式启用，迁移不为任何角色添加配置。
CREATE TABLE sys_role_open_scope (
 role_id CHAR(36) NOT NULL COMMENT '拥有开放读取配置的角色',
 resource_type VARCHAR(24) NOT NULL COMMENT '开放读取的资源类型',
 PRIMARY KEY (role_id,resource_type),
 FOREIGN KEY (role_id) REFERENCES sys_role(id)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
