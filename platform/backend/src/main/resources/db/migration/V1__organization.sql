CREATE TABLE org_tree_lock (id INT PRIMARY KEY);
INSERT INTO org_tree_lock (id) VALUES (1);
CREATE TABLE sys_institution (
 id CHAR(36) PRIMARY KEY, code VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 name VARCHAR(100) NOT NULL, name_key VARCHAR(100) NOT NULL, parent_id CHAR(36),
 parent_key CHAR(36) NOT NULL, type_code VARCHAR(64) NOT NULL, status VARCHAR(16) NOT NULL,
 version BIGINT NOT NULL, created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
 CONSTRAINT uk_institution_code UNIQUE(code), CONSTRAINT uk_institution_name UNIQUE(parent_key,name_key),
 CONSTRAINT fk_institution_parent FOREIGN KEY(parent_id) REFERENCES sys_institution(id)
);
CREATE TABLE sys_department (
 id CHAR(36) PRIMARY KEY, institution_id CHAR(36) NOT NULL,
 code VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 name VARCHAR(100) NOT NULL, name_key VARCHAR(100) NOT NULL, parent_id CHAR(36), parent_key CHAR(36) NOT NULL,
 status VARCHAR(16) NOT NULL, version BIGINT NOT NULL,
 created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
 CONSTRAINT uk_department_code UNIQUE(code), CONSTRAINT uk_department_name UNIQUE(institution_id,parent_key,name_key),
 CONSTRAINT uk_department_institution_id UNIQUE(institution_id,id),
 CONSTRAINT fk_department_institution FOREIGN KEY(institution_id) REFERENCES sys_institution(id),
 CONSTRAINT fk_department_parent FOREIGN KEY(institution_id,parent_id) REFERENCES sys_department(institution_id,id)
);
CREATE TABLE sys_org_code_tombstone (kind VARCHAR(16) NOT NULL, code VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL, PRIMARY KEY(kind,code));
CREATE TABLE sys_org_audit (id CHAR(36) PRIMARY KEY, actor VARCHAR(128) NOT NULL, action VARCHAR(40) NOT NULL, object_id CHAR(36), result VARCHAR(20) NOT NULL, detail JSON, occurred_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6));
CREATE TABLE sys_outbox (id CHAR(36) PRIMARY KEY, aggregate_type VARCHAR(32) NOT NULL, aggregate_id CHAR(36) NOT NULL, aggregate_version BIGINT NOT NULL, payload JSON NOT NULL, status VARCHAR(16) NOT NULL DEFAULT 'PENDING', created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6));
