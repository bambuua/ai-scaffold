ALTER TABLE org_tree_lock ADD COLUMN revision BIGINT NOT NULL DEFAULT 0;
ALTER TABLE sys_org_audit ADD COLUMN object_type VARCHAR(32), ADD COLUMN trace_id VARCHAR(64);
ALTER TABLE sys_outbox ADD COLUMN attempts INT NOT NULL DEFAULT 0, ADD COLUMN next_attempt_at TIMESTAMP(6) NULL;
CREATE TABLE sys_org_dictionary (
 kind VARCHAR(32) NOT NULL, code VARCHAR(64) NOT NULL, label VARCHAR(100) NOT NULL,
 enabled BOOLEAN NOT NULL DEFAULT TRUE, PRIMARY KEY(kind,code)
);
INSERT INTO sys_org_dictionary(kind,code,label) VALUES
 ('INSTITUTION','HEADQUARTERS','总机构'),('INSTITUTION','BRANCH','分支机构'),
 ('INSTITUTION','SUBSIDIARY','子公司'),('INSTITUTION','DIVISION','事业部'),('INSTITUTION','OTHER','其他'),
 ('DEPARTMENT','BUSINESS','业务部门'),('DEPARTMENT','TECHNOLOGY','技术部门'),
 ('DEPARTMENT','MANAGEMENT','管理部门'),('DEPARTMENT','OTHER','其他');
CREATE TABLE sys_org_reference (
 id CHAR(36) PRIMARY KEY, source_module VARCHAR(64) NOT NULL, object_kind VARCHAR(32) NOT NULL,
 object_id CHAR(36) NOT NULL, active BOOLEAN NOT NULL DEFAULT TRUE,
 created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), INDEX idx_org_reference(object_kind,object_id)
);
INSERT INTO sys_org_module_state(module_name,state,schema_version) VALUES
 ('identity','NOT_INSTALLED','F01_ONLY_V3'),('asset','NOT_INSTALLED','F01_ONLY_V3'),
 ('engineering','NOT_INSTALLED','F01_ONLY_V3'),('connector','NOT_INSTALLED','F01_ONLY_V3');
CREATE TABLE sys_org_import_job (
 id CHAR(36) PRIMARY KEY, actor VARCHAR(128) NOT NULL, status VARCHAR(24) NOT NULL,
 payload LONGTEXT NOT NULL, errors LONGTEXT NOT NULL, revision BIGINT NOT NULL,
 preview_token CHAR(36) NOT NULL, expires_at TIMESTAMP(6) NOT NULL,
 created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), committed_at TIMESTAMP(6) NULL
);
