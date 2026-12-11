-- 为两类字典条目统计当前引用，保持原业务表结构和数据不变。
CREATE INDEX ix_institution_dictionary_type ON sys_institution(type_code);
CREATE INDEX ix_department_dictionary_type ON sys_department(type_code);
