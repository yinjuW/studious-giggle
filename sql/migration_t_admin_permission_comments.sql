-- 为已有库 t_admin_permission 各列补充 COMMENT（Navicat「注释」列会显示）。
-- 在目标库执行一次即可；若表不存在请先执行 trip_lite.sql 建表脚本。

ALTER TABLE `t_admin_permission`
  MODIFY COLUMN `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
  MODIFY COLUMN `role_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '后台角色编码：SUPER_ADMIN/OPERATOR/VIEWER，与 t_admin_user.role_code 一致',
  MODIFY COLUMN `module_key` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '管理端功能模块键，与前端侧栏 permissionKey、拦截器路由映射一致（如 flight_manage、order_manage）',
  MODIFY COLUMN `can_access` tinyint(4) NOT NULL DEFAULT 0 COMMENT '是否允许访问该模块：1-可访问 0-禁止；保存权限矩阵时更新',
  MODIFY COLUMN `create_time` datetime NULL DEFAULT CURRENT_TIMESTAMP COMMENT '首次写入该角色-模块行的时间',
  MODIFY COLUMN `update_time` datetime NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最近一次修改 can_access 或整行刷新的时间';

ALTER TABLE `t_admin_permission` COMMENT = '管理端角色-模块访问权限矩阵';
