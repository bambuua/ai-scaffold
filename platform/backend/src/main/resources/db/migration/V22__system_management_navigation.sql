-- 发布已构建页面入口，不为已有角色自动发放菜单或接口授权。
INSERT INTO sys_menu_node
 (id,code,name,type,parent_id,page_key,route_path,permission_code,sort_order,created_by,updated_by)
VALUES
 ('07000000-0000-0000-0001-000000000001','system.settings','系统配置','PAGE',
  '04010000-0000-0000-0000-000000000001','system-settings','/system-settings','system.settings.read',70,'migration','migration'),
 ('07000000-0000-0000-0001-000000000002','system.dictionaries','数据字典','PAGE',
  '04010000-0000-0000-0000-000000000001','system-dictionaries','/system-dictionaries','system.dictionary.read',80,'migration','migration');
