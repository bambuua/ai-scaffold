-- 数据库保留文件业务状态，实际对象存放在配置的私有存储。
CREATE TABLE sys_file (
 id CHAR(36) PRIMARY KEY COMMENT '文件标识和不可猜测的对象键',
 owner_id VARCHAR(128) NOT NULL COMMENT '可信认证主体',
 operation_key CHAR(36) NOT NULL COMMENT '客户端可重试的上传标识',
 name VARCHAR(180) NOT NULL COMMENT '安全下载名称',
 media_type VARCHAR(100) NULL COMMENT '实际检测的媒体类型',
 byte_size BIGINT NOT NULL COMMENT '对象原始字节数',
 sha256 CHAR(64) NULL COMMENT '内容摘要',
 driver VARCHAR(16) NOT NULL COMMENT '实际存储驱动',
 status VARCHAR(20) NOT NULL COMMENT '文件生命周期状态',
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT 'UTC 创建时间',
 updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
 UNIQUE KEY uk_file_operation(owner_id,operation_key),
 INDEX ix_file_owner(owner_id,status,created_at,id),
 INDEX ix_file_cleanup(status,updated_at,id)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE TABLE sys_file_reference (
 resource_type VARCHAR(64) NOT NULL COMMENT '业务资源类型',
 resource_id CHAR(36) NOT NULL COMMENT '业务资源标识',
 file_id CHAR(36) NOT NULL COMMENT '引用文件',
 PRIMARY KEY(resource_type,resource_id,file_id),
 INDEX ix_file_reference(file_id),
 FOREIGN KEY(file_id) REFERENCES sys_file(id)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
