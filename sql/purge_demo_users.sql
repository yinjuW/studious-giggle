-- =============================================================================
-- 清理「demo_u_数字」批量测试用户（与仓库 sql/trip_lite.sql 中 BULK 种子一致）
-- 保留：admin、li_ming、李民浩 等正常种子账号（用户名不匹配 ^demo_u_[0-9]+$）
-- 使用前请先备份数据库；在 trip_lite 库执行：mysql -uroot -p trip_lite < sql/purge_demo_users.sql
-- =============================================================================

SET NAMES utf8mb4;

START TRANSACTION;

SET @old_fk_checks = @@FOREIGN_KEY_CHECKS;
SET FOREIGN_KEY_CHECKS = 0;

-- 后台管理员绑定（仅删 demo 用户对应的行，不动 admin / op_admin_test）
DELETE au FROM t_admin_user au
INNER JOIN t_user u ON u.user_id = au.user_id
WHERE u.username REGEXP '^demo_u_[0-9]+$';

-- 站内信
DELETE m FROM t_user_message m
INNER JOIN t_user u ON u.user_id = m.user_id
WHERE u.username REGEXP '^demo_u_[0-9]+$';

-- 支付记录（机票）
DELETE p FROM t_payment p
INNER JOIN t_flight_order fo ON p.order_type = 'FLIGHT' AND p.order_id = fo.order_id
INNER JOIN t_user u ON fo.user_id = u.user_id
WHERE u.username REGEXP '^demo_u_[0-9]+$';

-- 锁座（先于订单删除更稳妥）
DELETE sh FROM t_seat_hold sh
INNER JOIN t_user u ON u.user_id = sh.user_id
WHERE u.username REGEXP '^demo_u_[0-9]+$';

-- 候补
DELETE w FROM t_waitlist w
INNER JOIN t_user u ON u.user_id = w.user_id
WHERE u.username REGEXP '^demo_u_[0-9]+$';

-- 额外行李（若存在；依赖机票订单，须先于订单删除）
DELETE b FROM t_baggage_service b
INNER JOIN t_user u ON b.user_id = u.user_id
WHERE u.username REGEXP '^demo_u_[0-9]+$';

-- 机票订单（关联值机/特服等若存在 ON DELETE CASCADE 会一并清理）
DELETE fo FROM t_flight_order fo
INNER JOIN t_user u ON fo.user_id = u.user_id
WHERE u.username REGEXP '^demo_u_[0-9]+$';

-- 乘机人
DELETE p FROM t_passenger p
INNER JOIN t_user u ON p.user_id = u.user_id
WHERE u.username REGEXP '^demo_u_[0-9]+$';

-- 攻略收藏 / 点赞
DELETE c FROM t_strategy_collect c
INNER JOIN t_user u ON c.user_id = u.user_id
WHERE u.username REGEXP '^demo_u_[0-9]+$';

DELETE l FROM t_strategy_like l
INNER JOIN t_user u ON l.user_id = u.user_id
WHERE u.username REGEXP '^demo_u_[0-9]+$';

-- 特殊旅客服务申请（按用户删；订单侧已由上删除）
DELETE s FROM t_special_passenger_service s
INNER JOIN t_user u ON s.user_id = u.user_id
WHERE u.username REGEXP '^demo_u_[0-9]+$';

-- 用户主表
DELETE FROM t_user WHERE username REGEXP '^demo_u_[0-9]+$';

SET FOREIGN_KEY_CHECKS = @old_fk_checks;

-- 下一自增 id：当前最大 user_id + 1（若库中仍有 op_admin_test 等高位 id，会保持在其后）
SET @m := (SELECT IFNULL(MAX(user_id), 0) + 1 FROM t_user);
SET @sql := CONCAT('ALTER TABLE t_user AUTO_INCREMENT = ', @m);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

COMMIT;
