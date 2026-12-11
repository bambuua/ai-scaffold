-- 将已有记录迁入统一审计存储；业务模块不再维护自己的审计表。
RENAME TABLE sys_org_audit TO sys_audit_log;
ALTER TABLE sys_audit_log
 ADD COLUMN module VARCHAR(64) NOT NULL DEFAULT 'organization',
 MODIFY COLUMN action VARCHAR(64) NOT NULL,
 MODIFY COLUMN object_type VARCHAR(64) NULL,
 MODIFY COLUMN object_id VARCHAR(128) NULL,
 ADD INDEX idx_audit_module_object_time(module,object_id,occurred_at,id);
