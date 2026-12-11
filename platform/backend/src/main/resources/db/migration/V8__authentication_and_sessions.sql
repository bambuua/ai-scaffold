-- F03新增认证与会话能力，不改变任何既有密码或用户归属。
ALTER TABLE sys_user ADD COLUMN access_version BIGINT NOT NULL DEFAULT 0 COMMENT '组织与状态访问版本';
CREATE TABLE sys_auth_account (
 id CHAR(36) PRIMARY KEY, subject_kind VARCHAR(16) NOT NULL, subject_id VARCHAR(128) COLLATE utf8mb4_bin NOT NULL,
 password_hash VARCHAR(512), password_state VARCHAR(24) NOT NULL, auth_epoch BIGINT NOT NULL DEFAULT 0,
 failed_count INT NOT NULL DEFAULT 0, failure_window_started DATETIME(6), locked_until DATETIME(6),password_changed_at DATETIME(6),version BIGINT NOT NULL DEFAULT 0,
 UNIQUE KEY uk_auth_subject(subject_kind,subject_id)
) COMMENT='认证元数据与本地凭据，引导密码保持原表';
CREATE TABLE sys_auth_ticket (
 id CHAR(36) PRIMARY KEY,auth_account_id CHAR(36) NOT NULL,purpose VARCHAR(24) NOT NULL,token_hash BINARY(32) NOT NULL,state VARCHAR(16) NOT NULL,
 auth_epoch BIGINT NOT NULL,expires_at DATETIME(6) NOT NULL,consumed_at DATETIME(6),issued_by VARCHAR(128) NOT NULL,reason VARCHAR(500) NOT NULL,version BIGINT NOT NULL DEFAULT 0,
 UNIQUE KEY uk_auth_ticket_hash(token_hash),KEY idx_ticket_account(auth_account_id,state),KEY idx_ticket_expiry(expires_at,state)
) COMMENT='单次设置票据，仅保存摘要';
CREATE TABLE sys_registration_application (
 id CHAR(36) PRIMARY KEY,username VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,display_name VARCHAR(100) NOT NULL,email VARCHAR(254) NOT NULL,description VARCHAR(500) NOT NULL,
 state VARCHAR(16) NOT NULL,pending_username VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin,user_id CHAR(36),reviewed_by VARCHAR(128),review_reason VARCHAR(500),reviewed_at DATETIME(6),
 created_at DATETIME(6) NOT NULL,updated_at DATETIME(6) NOT NULL,version BIGINT NOT NULL DEFAULT 0,UNIQUE KEY uk_pending_registration(pending_username),KEY idx_registration_state(state,created_at,id)
) COMMENT='审核注册申请，不代表正式用户';
CREATE TABLE sys_external_identity_binding (
 id CHAR(36) PRIMARY KEY,auth_account_id CHAR(36) NOT NULL,provider_key VARCHAR(64) CHARACTER SET ascii NOT NULL,issuer VARCHAR(512) COLLATE utf8mb4_bin NOT NULL,subject VARCHAR(255) COLLATE utf8mb4_bin NOT NULL,
 state VARCHAR(16) NOT NULL,reason VARCHAR(500) NOT NULL,created_by VARCHAR(128) NOT NULL,revoked_by VARCHAR(128),created_at DATETIME(6) NOT NULL,revoked_at DATETIME(6),version BIGINT NOT NULL DEFAULT 0,
 UNIQUE KEY uk_external_subject(provider_key,subject),UNIQUE KEY uk_external_account(auth_account_id,provider_key)
) COMMENT='可信OIDC身份显式绑定';
CREATE TABLE sys_auth_policy (id INT PRIMARY KEY,registration_mode VARCHAR(16) NOT NULL DEFAULT 'CLOSED',version BIGINT NOT NULL DEFAULT 0,updated_by VARCHAR(128),updated_at DATETIME(6));
INSERT INTO sys_auth_policy(id,registration_mode,version) VALUES(1,'CLOSED',0);
CREATE TABLE sys_auth_session (
 id CHAR(36) PRIMARY KEY,auth_account_id CHAR(36) NOT NULL,repository_session_id VARCHAR(128) COLLATE utf8mb4_bin NOT NULL,store_backend VARCHAR(16) NOT NULL,subject_kind VARCHAR(16) NOT NULL,
 username_snapshot VARCHAR(128) NOT NULL,display_name_snapshot VARCHAR(100) NOT NULL,login_method VARCHAR(24) NOT NULL,login_ip VARCHAR(45),user_agent VARCHAR(512),
 authenticated_at DATETIME(6) NOT NULL,last_access_at DATETIME(6) NOT NULL,idle_expires_at DATETIME(6) NOT NULL,absolute_expires_at DATETIME(6) NOT NULL,
 auth_epoch BIGINT NOT NULL,user_access_version BIGINT NOT NULL,state VARCHAR(16) NOT NULL,end_reason VARCHAR(64),ended_at DATETIME(6),version BIGINT NOT NULL DEFAULT 0,
 UNIQUE KEY uk_repository_session(repository_session_id),KEY idx_session_expiry(state,idle_expires_at),KEY idx_session_account(auth_account_id,state,last_access_at,id),KEY idx_session_store(store_backend,state,last_access_at,id)
) COMMENT='短期会话管理目录，不保存Session属性或权限';
INSERT INTO sys_auth_account(id,subject_kind,subject_id,password_state) SELECT UUID(),'BOOTSTRAP',username,'READY' FROM sys_bootstrap_user;
-- 以下会话结构取自Spring Session 4.1.2官方MySQL脚本，交由Flyway纳管。
CREATE TABLE SPRING_SESSION (
	PRIMARY_ID CHAR(36) NOT NULL,
	SESSION_ID CHAR(36) NOT NULL,
	CREATION_TIME BIGINT NOT NULL,
	LAST_ACCESS_TIME BIGINT NOT NULL,
	MAX_INACTIVE_INTERVAL INT NOT NULL,
	EXPIRY_TIME BIGINT NOT NULL,
	PRINCIPAL_NAME VARCHAR(100),
	CONSTRAINT SPRING_SESSION_PK PRIMARY KEY (PRIMARY_ID)
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;

CREATE UNIQUE INDEX SPRING_SESSION_IX1 ON SPRING_SESSION (SESSION_ID);
CREATE INDEX SPRING_SESSION_IX2 ON SPRING_SESSION (EXPIRY_TIME);
CREATE INDEX SPRING_SESSION_IX3 ON SPRING_SESSION (PRINCIPAL_NAME);

CREATE TABLE SPRING_SESSION_ATTRIBUTES (
	SESSION_PRIMARY_ID CHAR(36) NOT NULL,
	ATTRIBUTE_NAME VARCHAR(200) NOT NULL,
	ATTRIBUTE_BYTES BLOB NOT NULL,
	CONSTRAINT SPRING_SESSION_ATTRIBUTES_PK PRIMARY KEY (SESSION_PRIMARY_ID, ATTRIBUTE_NAME),
	CONSTRAINT SPRING_SESSION_ATTRIBUTES_FK FOREIGN KEY (SESSION_PRIMARY_ID) REFERENCES SPRING_SESSION(PRIMARY_ID) ON DELETE CASCADE
) ENGINE=InnoDB ROW_FORMAT=DYNAMIC;
