-- Erupt 2.5.0 管理后台菜单与按钮权限注册（幂等）
-- 将 @Erupt 模型 ElderCareProfileErupt 挂到「系统管理」下，并赋予 ADD/EDIT/DELETE/EXPORT 按钮权限。
-- 该表与 backend 的 MyBatis sys_user 表是同一张表，两端数据实时一致。
INSERT IGNORE INTO `e_upms_menu`
  (`id`, `code`, `name`, `type`, `value`, `parent_menu_id`, `sort`, `status`, `create_time`, `update_time`)
VALUES
  (901, 'ElderCareProfileErupt', '演示档案（老人/家属/护理员）', 'table', 'ElderCareProfileErupt', 1, 50, 1, NOW(), NOW()),
  (902, 'ElderCareProfileErupt@ADD', 'ADD', 'button', 'ElderCareProfileErupt@ADD', 901, 10, 1, NOW(), NOW()),
  (903, 'ElderCareProfileErupt@EDIT', 'EDIT', 'button', 'ElderCareProfileErupt@EDIT', 901, 20, 1, NOW(), NOW()),
  (904, 'ElderCareProfileErupt@DELETE', 'DELETE', 'button', 'ElderCareProfileErupt@DELETE', 901, 30, 1, NOW(), NOW()),
  (905, 'ElderCareProfileErupt@EXPORT', 'EXPORT', 'button', 'ElderCareProfileErupt@EXPORT', 901, 40, 1, NOW(), NOW());
