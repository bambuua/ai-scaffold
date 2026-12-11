-- 清理失败退避，保留原文件状态与引用。
ALTER TABLE sys_file
 ADD COLUMN cleanup_attempts INT NOT NULL DEFAULT 0 COMMENT '已认领的清理次数',
 ADD COLUMN cleanup_next_at DATETIME(6) NULL COMMENT '下次允许清理的 UTC 时间',
 ADD INDEX ix_file_cleanup_due(driver,status,cleanup_next_at,updated_at,id);
