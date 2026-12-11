-- 发布通知与文件治理入口，不隐式扩大已有角色权限。
INSERT INTO sys_menu_node
 (id,code,name,type,parent_id,page_key,route_path,permission_code,sort_order,created_by,updated_by)
VALUES
 ('07000000-0000-0000-0001-000000000003','system.notices','通知管理','PAGE',
  '04010000-0000-0000-0000-000000000001','system-notices','/system-notices','system.notice.read',90,'migration','migration'),
 ('07000000-0000-0000-0001-000000000004','system.files','文件管理','PAGE',
  '04010000-0000-0000-0000-000000000001','system-files','/system-files','system.file.read',100,'migration','migration');
