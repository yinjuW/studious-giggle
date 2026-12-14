-- =============================================================================
-- 仅保留 t_user.user_id 为 1～12 的账号，删除其余用户及其「挂在该用户下」的业务数据。
-- 不删除：航班/城市/酒店主数据、与保留用户无关的公共数据（「有关联的可以留下」指主数据侧不动）。
-- 会删除：user_id ∉ (1..12) 的订单/支付/锁座/候补/乘机人/收藏点赞/站内信/管理员绑定等，再删用户行。
-- 执行前请备份 trip_lite；在 Navicat「查询」中整段执行，勿在表网格里逐行删。
-- =============================================================================

SET NAMES utf8mb4;

START TRANSACTION;

SET @old_fk_checks = @@FOREIGN_KEY_CHECKS;
SET FOREIGN_KEY_CHECKS = 0;

-- 审核人若指向将被删除的用户，先置空（列可空，避免残留外键语义问题）
UPDATE t_special_passenger_service
SET audit_user_id = NULL
WHERE audit_user_id IS NOT NULL
  AND audit_user_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

DELETE au FROM t_admin_user au
WHERE au.user_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

DELETE m FROM t_user_message m
WHERE m.user_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

DELETE p FROM t_payment p
INNER JOIN t_flight_order fo ON p.order_type = 'FLIGHT' AND p.order_id = fo.order_id
WHERE fo.user_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

DELETE sh FROM t_seat_hold sh
WHERE sh.user_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

DELETE w FROM t_waitlist w
WHERE w.user_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

DELETE b FROM t_baggage_service b
WHERE b.user_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

DELETE fo FROM t_flight_order fo
WHERE fo.user_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

DELETE p FROM t_passenger p
WHERE p.user_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

DELETE c FROM t_strategy_collect c
WHERE c.user_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

DELETE l FROM t_strategy_like l
WHERE l.user_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

DELETE s FROM t_special_passenger_service s
WHERE s.user_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

DELETE FROM t_user
WHERE user_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

SET FOREIGN_KEY_CHECKS = @old_fk_checks;

SET @m := (SELECT IFNULL(MAX(user_id), 0) + 1 FROM t_user);
SET @sql := CONCAT('ALTER TABLE t_user AUTO_INCREMENT = ', @m);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

COMMIT;
