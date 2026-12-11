-- 支持跨模块时间窗口与追踪 ID 定位，保留原审计记录。
CREATE INDEX ix_audit_time_id ON sys_audit_log(occurred_at,id);
CREATE INDEX ix_audit_trace_time ON sys_audit_log(trace_id,occurred_at,id);
INSERT INTO sys_menu_node
 (id,code,name,type,parent_id,page_key,route_path,permission_code,sort_order,created_by,updated_by)
VALUES
 ('08000000-0000-0000-0001-000000000001','system.audit-logs','操作审计','PAGE',
  '04010000-0000-0000-0000-000000000001','audit-logs','/audit-logs','audit.log.read',110,'migration','migration'),
 ('08000000-0000-0000-0001-000000000002','system.security-overview','安全概览','PAGE',
  '04010000-0000-0000-0000-000000000001','security-overview','/security-overview','security.overview.read',120,'migration','migration');
