-- 保留原节点ID和所有授权关联。
ALTER TABLE sys_menu_node ADD COLUMN route_path VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '页面站内路由';
UPDATE sys_menu_node SET route_path=CONCAT('/',page_key) WHERE type='PAGE' AND page_key IS NOT NULL;
ALTER TABLE sys_menu_node ADD UNIQUE KEY uk_menu_route_path(route_path);
