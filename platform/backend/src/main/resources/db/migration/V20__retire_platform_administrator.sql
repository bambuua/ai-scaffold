-- 保留内置角色稳定ID和历史审计，仅撤销其有效关联。
DELETE ur FROM sys_user_role ur JOIN sys_role r ON r.id=ur.role_id
WHERE r.kind='BUILTIN' AND r.code='platform.admin';
UPDATE sys_role SET status='DISABLED',deleted_at=COALESCE(deleted_at,UTC_TIMESTAMP(6)),
  updated_by='migration',version=version+1 WHERE kind='BUILTIN' AND code='platform.admin' AND deleted_at IS NULL;
UPDATE sys_authorization_state SET revision=revision+1 WHERE id=1;
UPDATE sys_api_resource SET enabled=FALSE,organization_eligible=FALSE
WHERE method='POST' AND path='/api/v1/users/{id}/platform-administrator';
