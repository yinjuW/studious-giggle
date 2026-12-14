-- =============================================================================
-- 航班表 t_flight：固定保留 flight_id = 1～12 的 12 条种子数据。
-- 对其余航班：仅删除「没有任何业务引用」的行（避免外键 1451）。
-- 若执行后仍剩大量航班（多为 BULK 订单仍引用），请改用：
--   sql/purge_flights_keep_1_to_12_cascade.sql（先删订单再删航班，可大幅清空 demo）。
-- 引用检测表：t_flight_order、t_seat_hold、t_waitlist、t_baggage_service（与 trip_lite 结构一致）。
-- 若某 demo 航班仍有订单/锁座/候补/行李记录，本脚本不会删该航班（「有关联的可以留下」）。
-- 执行前请备份；在 Navicat「查询」中整段执行。
-- =============================================================================

SET NAMES utf8mb4;

START TRANSACTION;

DELETE f FROM t_flight f
WHERE f.flight_id NOT IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12)
  AND NOT EXISTS (SELECT 1 FROM t_flight_order o WHERE o.flight_id = f.flight_id)
  AND NOT EXISTS (SELECT 1 FROM t_seat_hold sh WHERE sh.flight_id = f.flight_id)
  AND NOT EXISTS (SELECT 1 FROM t_waitlist w WHERE w.flight_id = f.flight_id)
  AND NOT EXISTS (SELECT 1 FROM t_baggage_service b WHERE b.flight_id = f.flight_id);

SET @m := (SELECT IFNULL(MAX(flight_id), 0) + 1 FROM t_flight);
SET @sql := CONCAT('ALTER TABLE t_flight AUTO_INCREMENT = ', @m);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

COMMIT;
