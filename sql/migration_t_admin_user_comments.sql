-- 为已有库 t_admin_user 各列补充 COMMENT（Navicat「注释」列显示）。
-- 在目标库执行一次即可。

ALTER TABLE `t_admin_user`
  MODIFY COLUMN `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
  MODIFY COLUMN `user_id` bigint(20) NOT NULL COMMENT '关联前台用户ID，FK—t_user.user_id；每名管理员对应唯一一行',
  MODIFY COLUMN `role_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'OPERATOR' COMMENT '后台角色编码：SUPER_ADMIN/OPERATOR/VIEWER；与 t_admin_permission.role_code 对应',
  MODIFY COLUMN `status` tinyint(4) NOT NULL DEFAULT 1 COMMENT '管理员身份是否有效：1-启用 0-禁用；禁用后不可登录管理端',
  MODIFY COLUMN `create_time` datetime NULL DEFAULT CURRENT_TIMESTAMP COMMENT '绑定为管理员的时间',
  MODIFY COLUMN `update_time` datetime NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '角色或状态等字段最后更新时间';

ALTER TABLE `t_admin_user` COMMENT = '管理员身份扩展表：t_user 与后台角色的绑定';
