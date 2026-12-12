-- 保留原主键及历史审计关联，删除后不得将同一编码重新分配给其他含义。
ALTER TABLE sys_dictionary_type ADD COLUMN deleted_at DATETIME(6) NULL COMMENT '字典类型删除时间';
ALTER TABLE sys_org_dictionary ADD COLUMN deleted_at DATETIME(6) NULL COMMENT '字典项删除时间';
