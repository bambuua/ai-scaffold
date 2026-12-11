-- 已删除仓库记录不再重复占用重试批次；失败记录继续保留撤销权威状态。
ALTER TABLE sys_auth_session ADD COLUMN repository_deleted BOOLEAN NOT NULL DEFAULT FALSE COMMENT '当前仓库记录已删除';
CREATE INDEX idx_auth_session_cleanup ON sys_auth_session(store_backend,repository_deleted,last_access_at);
