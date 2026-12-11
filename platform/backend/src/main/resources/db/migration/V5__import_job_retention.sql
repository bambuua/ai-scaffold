-- 只保留确认幂等和审计所需摘要，提交成功后移除上传行快照。
ALTER TABLE sys_org_import_job ADD COLUMN row_count INT NOT NULL DEFAULT 0,
 ADD COLUMN file_sha256 CHAR(64) NULL,
 ADD INDEX idx_import_expiry(status,expires_at),
 ADD INDEX idx_import_committed(status,committed_at);
UPDATE sys_org_import_job SET row_count=JSON_LENGTH(payload);
UPDATE sys_org_import_job SET payload='[]',errors='[]' WHERE status='COMMITTED';
