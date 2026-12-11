-- 组织授予从空配置开始，现有直接授权不受影响。
CREATE TABLE sys_org_role_grant (
 id CHAR(36) PRIMARY KEY COMMENT '组织授权ID',
 org_type VARCHAR(16) NOT NULL COMMENT '机构或部门',
 org_id CHAR(36) NOT NULL COMMENT '组织锚点ID',
 role_id CHAR(36) NOT NULL COMMENT '自定义角色ID',
 coverage VARCHAR(24) NOT NULL DEFAULT 'DIRECT' COMMENT '仅本级或包含下级',
 status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '启停状态',
 version BIGINT NOT NULL DEFAULT 1 COMMENT '规则版本',
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间',
 created_by VARCHAR(128) NOT NULL COMMENT '创建人',
 updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '更新时间',
 updated_by VARCHAR(128) NOT NULL COMMENT '更新人',
 UNIQUE KEY uk_org_role_grant(org_type,org_id,role_id),
 KEY ix_org_grant_role(role_id,status),
 FOREIGN KEY(role_id) REFERENCES sys_role(id),
 CHECK(org_type IN ('INSTITUTION','DEPARTMENT')),
 CHECK(coverage IN ('DIRECT','SUBTREE')),
 CHECK(status IN ('ENABLED','DISABLED'))
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
ALTER TABLE sys_api_resource ADD COLUMN organization_eligible BOOLEAN NOT NULL DEFAULT FALSE COMMENT '发行目录允许通过组织授予';
