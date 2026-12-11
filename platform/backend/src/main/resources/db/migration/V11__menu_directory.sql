-- 菜单元数据独立于角色授权；保留旧数据、凭据及hash路径。
CREATE TABLE sys_menu_state (id INT PRIMARY KEY COMMENT '固定单例键', revision BIGINT NOT NULL COMMENT '导航变更版本');
INSERT INTO sys_menu_state VALUES(1,1);
CREATE TABLE sys_menu_node (
 id CHAR(36) PRIMARY KEY COMMENT '稳定节点ID',
 code VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '永久唯一编码',
 name VARCHAR(64) NOT NULL COMMENT '纯文本显示名称',
 type VARCHAR(16) NOT NULL COMMENT 'DIRECTORY/PAGE/BUTTON',
 parent_id CHAR(36) NULL COMMENT '直属父节点，根为空',
 page_key VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '页面白名单键',
 action_key VARCHAR(96) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '页面内发行操作键',
 permission_code VARCHAR(96) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '只读发行权限说明，不等于授权',
 icon_key VARCHAR(64) NULL COMMENT '图标白名单键',
 sort_order INT NOT NULL DEFAULT 0 COMMENT '同级顺序',
 status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '显式启停状态',
 hidden BOOLEAN NOT NULL DEFAULT FALSE COMMENT '仅影响导航显示',
 description VARCHAR(500) NULL COMMENT '管理备注',
 protected_node BOOLEAN NOT NULL DEFAULT FALSE COMMENT '系统维护入口保护',
 version BIGINT NOT NULL DEFAULT 1 COMMENT '乐观版本',
 deleted_at DATETIME(6) NULL COMMENT '逻辑删除UTC时间',
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建UTC时间',
 updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '更新UTC时间',
 created_by VARCHAR(128) NOT NULL COMMENT '创建主体',
 updated_by VARCHAR(128) NOT NULL COMMENT '最后更新主体',
 UNIQUE KEY uk_menu_code(code), UNIQUE KEY uk_menu_page(page_key), UNIQUE KEY uk_menu_action(action_key),
 KEY ix_menu_parent(parent_id,deleted_at,sort_order,id), KEY ix_menu_type(type,status,deleted_at),
 CONSTRAINT fk_menu_parent FOREIGN KEY(parent_id) REFERENCES sys_menu_node(id),
 CONSTRAINT ck_menu_type CHECK(type IN ('DIRECTORY','PAGE','BUTTON')),
 CONSTRAINT ck_menu_status CHECK(status IN ('ENABLED','DISABLED')),
 CONSTRAINT ck_menu_order CHECK(sort_order BETWEEN 0 AND 99999)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
INSERT INTO sys_menu_node(id,code,name,type,protected_node,created_by,updated_by) VALUES('04010000-0000-0000-0000-000000000001','system','平台管理','DIRECTORY',TRUE,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,page_key,permission_code,sort_order,protected_node,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000001','system.organization','组织管理','PAGE','04010000-0000-0000-0000-000000000001','organization','institution.read',10,TRUE,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000101','institution.create','新增机构','BUTTON','04010000-0000-0000-0001-000000000001','institution.create','institution.create',10,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000102','institution.update','编辑机构','BUTTON','04010000-0000-0000-0001-000000000001','institution.update','institution.update',20,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000103','institution.move','调整机构层级','BUTTON','04010000-0000-0000-0001-000000000001','institution.move','institution.move',30,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000104','institution.status','启停机构','BUTTON','04010000-0000-0000-0001-000000000001','institution.status','institution.status',40,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000105','institution.delete','删除机构','BUTTON','04010000-0000-0000-0001-000000000001','institution.delete','institution.delete',50,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000106','institution.import','导入机构','BUTTON','04010000-0000-0000-0001-000000000001','institution.import','institution.import',60,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000107','institution.export','导出机构','BUTTON','04010000-0000-0000-0001-000000000001','institution.export','institution.export',70,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000108','department.create','新增部门','BUTTON','04010000-0000-0000-0001-000000000001','department.create','department.create',80,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000109','department.update','编辑部门','BUTTON','04010000-0000-0000-0001-000000000001','department.update','department.update',90,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000110','department.move','调整部门层级','BUTTON','04010000-0000-0000-0001-000000000001','department.move','department.move',100,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000111','department.status','启停部门','BUTTON','04010000-0000-0000-0001-000000000001','department.status','department.status',110,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000112','department.delete','删除部门','BUTTON','04010000-0000-0000-0001-000000000001','department.delete','department.delete',120,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000113','department.import','导入部门','BUTTON','04010000-0000-0000-0001-000000000001','department.import','department.import',130,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000114','department.export','导出部门','BUTTON','04010000-0000-0000-0001-000000000001','department.export','department.export',140,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,page_key,permission_code,sort_order,protected_node,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000002','system.users','用户管理','PAGE','04010000-0000-0000-0000-000000000001','users','user.read',20,TRUE,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0002-000000000101','user.create','新增用户','BUTTON','04010000-0000-0000-0001-000000000002','user.create','user.create',10,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0002-000000000102','user.update','编辑用户','BUTTON','04010000-0000-0000-0001-000000000002','user.update','user.update',20,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0002-000000000103','user.status','调整用户状态','BUTTON','04010000-0000-0000-0001-000000000002','user.status','user.status',30,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0002-000000000104','user.organization.change','调整用户归属','BUTTON','04010000-0000-0000-0001-000000000002','user.organization.change','user.organization.change',40,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0002-000000000105','user.export','导出用户','BUTTON','04010000-0000-0000-0001-000000000002','user.export','user.export',50,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,page_key,permission_code,sort_order,protected_node,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000003','system.authentication','认证管理','PAGE','04010000-0000-0000-0000-000000000001','authentication','auth.registration.read',30,TRUE,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0003-000000000101','auth.registration.approve','通过申请','BUTTON','04010000-0000-0000-0001-000000000003','auth.registration.approve','auth.registration.approve',10,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0003-000000000102','auth.registration.reject','拒绝申请','BUTTON','04010000-0000-0000-0001-000000000003','auth.registration.reject','auth.registration.reject',20,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0003-000000000103','auth.policy.update','修改注册策略','BUTTON','04010000-0000-0000-0001-000000000003','auth.policy.update','auth.policy.update',30,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,page_key,permission_code,sort_order,protected_node,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000004','system.online','在线用户','PAGE','04010000-0000-0000-0000-000000000001','online','auth.session.read',40,TRUE,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0004-000000000101','auth.session.force','强退会话','BUTTON','04010000-0000-0000-0001-000000000004','auth.session.force','auth.session.force',10,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,page_key,permission_code,sort_order,protected_node,created_by,updated_by) VALUES('04010000-0000-0000-0001-000000000005','system.menus','菜单维护','PAGE','04010000-0000-0000-0000-000000000001','menus','menu.read',50,TRUE,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0005-000000000101','menu.create','新增菜单','BUTTON','04010000-0000-0000-0001-000000000005','menu.create','menu.create',10,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0005-000000000102','menu.update','编辑菜单','BUTTON','04010000-0000-0000-0001-000000000005','menu.update','menu.update',20,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0005-000000000103','menu.move','调整菜单层级','BUTTON','04010000-0000-0000-0001-000000000005','menu.move','menu.move',30,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0005-000000000104','menu.status','启停菜单','BUTTON','04010000-0000-0000-0001-000000000005','menu.status','menu.status',40,'migration','migration');
INSERT INTO sys_menu_node(id,code,name,type,parent_id,action_key,permission_code,sort_order,created_by,updated_by) VALUES('04010000-0000-0000-0005-000000000105','menu.delete','删除菜单','BUTTON','04010000-0000-0000-0001-000000000005','menu.delete','menu.delete',50,'migration','migration');
