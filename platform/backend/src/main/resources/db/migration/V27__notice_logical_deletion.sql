-- 删除标记保留已撤回公告及其版本，用于审计追溯。
ALTER TABLE sys_notice
 ADD COLUMN deleted_at DATETIME(6) NULL COMMENT '逻辑删除 UTC 时间',
 ADD INDEX ix_notice_live_status(deleted_at,status,published_at,id);
