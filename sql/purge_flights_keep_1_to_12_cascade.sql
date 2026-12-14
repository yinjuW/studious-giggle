-- =============================================================================
-- 强力清理：仅保留 t_flight.flight_id = 1～12 的 12 条种子航班。
-- 对其余 flight_id：先删机票支付、行李服务、锁座、候补、机票订单（含值机/特服等
--   在订单上的 ON DELETE CASCADE 子表），再删航班。可清掉大量 BULK demo。
-- 不删：用户表、城市机场、与 flight_id 1～12 相关的订单（仍挂在保留航班上）。
-- 执行前务必备份 trip_lite；在 Navicat「查询」中整段执行。
-- =============================================================================

SET NAMES utf8mb4;

START TRANSACTION;

SET @old_fk_checks = @@FOREIGN_KEY_CHECKS;
SET FOREIGN_KEY_CHECKS = 0;

-- 机票支付（先删，避免引用订单）
DELETE p FROM t_payment p
INNER JOIN t_flight_order fo ON p.order_type = 'FLIGHT' AND p.order_id = fo.order_id
WHERE fo.flight_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

-- 额外行李（挂订单）
DELETE b FROM t_baggage_service b
INNER JOIN t_flight_order fo ON b.order_id = fo.order_id
WHERE fo.flight_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

-- 锁座、候补（直接挂航班）
DELETE sh FROM t_seat_hold sh
WHERE sh.flight_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

DELETE w FROM t_waitlist w
WHERE w.flight_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

-- 机票订单（值机 t_checkin、特服订单链等随 CASCADE 删除）
DELETE fo FROM t_flight_order fo
WHERE fo.flight_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

-- 航班主表
DELETE FROM t_flight
WHERE flight_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);

SET FOREIGN_KEY_CHECKS = @old_fk_checks;

SET @m := (SELECT IFNULL(MAX(flight_id), 0) + 1 FROM t_flight);
SET @sql := CONCAT('ALTER TABLE t_flight AUTO_INCREMENT = ', @m);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

COMMIT;
