-- 公开业务配置不存储部署密钥。
CREATE TABLE sys_setting_value (
 setting_key VARCHAR(96) PRIMARY KEY COMMENT '发行声明的配置键',
 value_text VARCHAR(500) NOT NULL COMMENT '已验证的业务配置值',
 version BIGINT NOT NULL COMMENT '乐观版本',
 updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '更新时间',
 updated_by VARCHAR(128) NOT NULL COMMENT '操作主体'
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
-- 扩展现有组织字典，保留历史编码、标签和所有引用。
ALTER TABLE sys_org_dictionary
 ADD COLUMN sort_order INT NOT NULL DEFAULT 0 COMMENT '显示顺序',
 ADD COLUMN version BIGINT NOT NULL DEFAULT 1 COMMENT '资料版本',
 ADD INDEX ix_org_dictionary_order(kind,enabled,sort_order,code);
