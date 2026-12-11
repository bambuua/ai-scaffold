ALTER TABLE sys_institution MODIFY name_key VARCHAR(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL;
ALTER TABLE sys_department MODIFY name_key VARCHAR(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL;
UPDATE sys_institution SET name_key=LOWER(TRIM(name));
UPDATE sys_department SET name_key=LOWER(TRIM(name));
CREATE INDEX idx_institution_status ON sys_institution(status);
CREATE INDEX idx_department_status ON sys_department(status);
