-- 迁移不授予任何数据范围，既有自定义角色继续默认拒绝。
CREATE TABLE sys_role_data_scope (
 id CHAR(36) PRIMARY KEY COMMENT '规则稳定ID',
 role_id CHAR(36) NOT NULL COMMENT '配置该范围的角色',
 resource_type VARCHAR(24) NOT NULL COMMENT '受控业务资源类型',
 scope_kind VARCHAR(32) NOT NULL COMMENT '受控范围来源',
 anchor_id VARCHAR(36) NOT NULL DEFAULT '' COMMENT '显式锚点，无锚点为空串',
 include_descendants BOOLEAN NOT NULL DEFAULT FALSE COMMENT '是否显式包含下级',
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间',
 created_by VARCHAR(128) NOT NULL COMMENT '创建主体',
 UNIQUE KEY uk_role_data_scope(role_id,resource_type,scope_kind,anchor_id,include_descendants),
 KEY ix_data_scope_anchor(resource_type,scope_kind,anchor_id),
 FOREIGN KEY(role_id) REFERENCES sys_role(id)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
