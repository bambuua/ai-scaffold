-- 每行只表达一个对象动作，不迁移或推导任何已有角色权限。
CREATE TABLE sys_resource_grant (
 id CHAR(36) PRIMARY KEY COMMENT '授权记录标识',
 resource_type VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '业务声明的类型',
 resource_id VARCHAR(128) COLLATE utf8mb4_0900_bin NOT NULL COMMENT '业务对象稳定标识',
 subject_type VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '用户、角色、直属机构或直属部门',
 subject_id CHAR(36) NOT NULL COMMENT '受让主体标识',
 action_code VARCHAR(48) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '业务动作',
 created_by VARCHAR(128) NOT NULL COMMENT '授权操作者',
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '授权时间',
 UNIQUE KEY uk_resource_subject_action(resource_type,resource_id,subject_type,subject_id,action_code),
 KEY ix_subject_actions(subject_type,subject_id,resource_type,action_code,resource_id)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
