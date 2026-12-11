-- F02用户账号与唯一归属历史；凭据由F03负责，账号永久保留。
CREATE TABLE sys_user (
 id VARCHAR(36) PRIMARY KEY COMMENT '稳定用户ID',
 username VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '规范化且不可复用账号',
 display_name VARCHAR(100) NOT NULL COMMENT '显示姓名',
 institution_id VARCHAR(36) NOT NULL COMMENT '唯一所属机构',
 department_id VARCHAR(36) NULL COMMENT '空表示机构直属',
 employee_no VARCHAR(64) NULL COMMENT '非唯一工号',
 email VARCHAR(254) NULL COMMENT '联系邮箱，非认证标识',
 phone VARCHAR(32) NULL COMMENT '联系电话',
 description VARCHAR(500) NULL COMMENT '用户说明',
 status VARCHAR(16) NOT NULL COMMENT 'ACTIVE/DISABLED/CLOSED',
 status_reason VARCHAR(500) NULL COMMENT '当前状态原因',
 version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
 created_by VARCHAR(100) NOT NULL COMMENT '创建主体',
 updated_by VARCHAR(100) NOT NULL COMMENT '最后修改主体',
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT 'UTC创建时间',
 updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT 'UTC更新时间',
 closed_at DATETIME(6) NULL COMMENT 'UTC注销时间',
 UNIQUE KEY uk_user_username(username), KEY idx_user_institution(institution_id,status,id), KEY idx_user_department(department_id,status,id)
) COMMENT='用户资料与唯一当前归属';
CREATE TABLE sys_user_org_history (
 id VARCHAR(36) PRIMARY KEY COMMENT '历史ID', user_id VARCHAR(36) NOT NULL COMMENT '稳定用户ID',
 from_institution_id VARCHAR(36) NULL COMMENT '原机构，初始为空', from_department_id VARCHAR(36) NULL COMMENT '原部门',
 to_institution_id VARCHAR(36) NOT NULL COMMENT '目标机构', to_department_id VARCHAR(36) NULL COMMENT '目标部门',
 reason VARCHAR(500) NOT NULL COMMENT '变更原因', operator_id VARCHAR(100) NOT NULL COMMENT '操作主体',
 changed_at DATETIME(6) NOT NULL COMMENT 'UTC变更时间', KEY idx_user_history(user_id,changed_at,id)
) COMMENT='用户归属不可变历史';
UPDATE sys_org_module_state SET state='INSTALLED',schema_version='F02_V1' WHERE module_name='identity';
