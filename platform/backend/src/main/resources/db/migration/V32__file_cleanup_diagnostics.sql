-- 保存有限的治理诊断，不存储驱动异常正文或对象路径。
ALTER TABLE sys_file
 ADD COLUMN cleanup_last_at DATETIME(6) NULL COMMENT '最近认领 UTC 时间',
 ADD COLUMN cleanup_error VARCHAR(48) NULL COMMENT '最近清理失败类别';
