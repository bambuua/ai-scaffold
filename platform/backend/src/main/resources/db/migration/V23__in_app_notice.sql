-- 通知正文及收件范围在发布时冻结，已读记录与内容独立。
CREATE TABLE sys_notice (
 id CHAR(36) PRIMARY KEY COMMENT '通知标识',
 title VARCHAR(120) NOT NULL COMMENT '标题',
 body TEXT NOT NULL COMMENT '纯文本正文',
 audience VARCHAR(16) NOT NULL COMMENT '全体或指定用户',
 status VARCHAR(16) NOT NULL COMMENT '草稿、发布或撤回',
 expires_at DATETIME(6) NULL COMMENT 'UTC 截止时间',
 published_at DATETIME(6) NULL COMMENT 'UTC 发布时间',
 published_by VARCHAR(128) NULL COMMENT '发布主体',
 withdrawn_by VARCHAR(128) NULL COMMENT '撤回主体',
 version BIGINT NOT NULL DEFAULT 1 COMMENT '乐观版本',
 INDEX ix_notice_publish(status,published_at,id),
 CHECK (audience IN ('ALL','TARGETED')),
 CHECK (status IN ('DRAFT','PUBLISHED','WITHDRAWN'))
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE sys_notice_target (
 notice_id CHAR(36) NOT NULL COMMENT '通知标识',
 user_id CHAR(36) NOT NULL COMMENT '权威用户标识',
 PRIMARY KEY(notice_id,user_id),
 INDEX ix_notice_target_user(user_id,notice_id),
 FOREIGN KEY(notice_id) REFERENCES sys_notice(id)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE sys_notice_read (
 notice_id CHAR(36) NOT NULL COMMENT '通知标识',
 actor VARCHAR(128) NOT NULL COMMENT '认证主体',
 read_at DATETIME(6) NOT NULL COMMENT '首次已读时间',
 PRIMARY KEY(notice_id,actor),
 FOREIGN KEY(notice_id) REFERENCES sys_notice(id)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
