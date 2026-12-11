-- 业务按稳定类型编码消费；目录只管理类型资料。
CREATE TABLE sys_dictionary_type (
 code VARCHAR(32) PRIMARY KEY COMMENT '稳定类型编码',
 name VARCHAR(64) NOT NULL COMMENT '类型名称',
 description VARCHAR(200) NOT NULL DEFAULT '' COMMENT '用途说明',
 sort_order INT NOT NULL DEFAULT 0 COMMENT '显示顺序',
 version BIGINT NOT NULL DEFAULT 1 COMMENT '乐观版本',
 updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
 INDEX ix_dictionary_type_sort(sort_order,code)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
INSERT INTO sys_dictionary_type(code,name,description,sort_order) VALUES
 ('INSTITUTION','机构类型','供机构管理业务使用',10),
 ('DEPARTMENT','部门类型','供部门管理业务使用',20);
INSERT INTO sys_dictionary_type(code,name)
 SELECT DISTINCT kind,kind FROM sys_org_dictionary WHERE kind NOT IN ('INSTITUTION','DEPARTMENT');
ALTER TABLE sys_org_dictionary ADD CONSTRAINT fk_org_dictionary_type
 FOREIGN KEY(kind) REFERENCES sys_dictionary_type(code);
