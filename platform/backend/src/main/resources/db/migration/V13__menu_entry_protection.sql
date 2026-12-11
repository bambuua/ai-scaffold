-- 恢复已确认的保护粒度：普通发行页面可移动/启停/显隐，维护入口仍不可隐藏。
-- 发行页面由制品注册且使用稳定pageKey，删除在业务用例中统一阻断。
UPDATE sys_menu_node SET protected_node=FALSE
WHERE page_key IN ('organization','users','authentication','online');
