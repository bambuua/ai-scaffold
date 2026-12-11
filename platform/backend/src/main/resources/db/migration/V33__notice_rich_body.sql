ALTER TABLE sys_notice
  ADD COLUMN body_format VARCHAR(12) NOT NULL DEFAULT 'TEXT' COMMENT '正文字段解释方式',
  ADD COLUMN body_html TEXT NULL COMMENT '后端允许清单清洗后的富文本',
  ADD CONSTRAINT ck_notice_body_format CHECK (
    (body_format = 'TEXT' AND body_html IS NULL) OR
    (body_format = 'RICH_HTML' AND body_html IS NOT NULL)
  );
