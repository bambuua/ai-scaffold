ALTER TABLE sys_notice
  ADD COLUMN attachment_ids VARCHAR(739) NULL COMMENT '显式下载附件标识；旧通知为空并沿用原引用';
