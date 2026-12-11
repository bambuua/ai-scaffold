ALTER TABLE sys_institution ADD COLUMN short_name VARCHAR(100), ADD COLUMN manager_user_id CHAR(36), ADD COLUMN contact_name VARCHAR(100), ADD COLUMN contact_phone VARCHAR(32), ADD COLUMN description VARCHAR(500), ADD COLUMN sort_order INT NOT NULL DEFAULT 0;
ALTER TABLE sys_department ADD COLUMN type_code VARCHAR(64), ADD COLUMN manager_user_id CHAR(36), ADD COLUMN description VARCHAR(500), ADD COLUMN sort_order INT NOT NULL DEFAULT 0;
CREATE TABLE sys_org_module_state (module_name VARCHAR(64) PRIMARY KEY, state VARCHAR(24) NOT NULL, schema_version VARCHAR(64));
CREATE TABLE sys_bootstrap_user (username VARCHAR(128) PRIMARY KEY, password_hash VARCHAR(255) NOT NULL, created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6));
