-- =============================================================================
-- 一次性：历史订单按「计划到达已过」补 COMPLETED（与线上批处理逻辑对齐）
-- =============================================================================
-- 执行前务必备份相关表（示例，按实际库名调整）：
--   mysqldump -u... -p... your_db t_flight_order t_flight t_payment > backup_orders_$(date +%Y%m%d).sql
--
-- 说明：
--   1) 仅 PAID / CHECKED_IN -> COMPLETED；锚点为 t_flight.arrive_time（非起飞时间）。
--   2) 仅 f.status = 1 的有效航班。
--   3) 排除：refund_reason 已填但 refund_time 仍为 NULL（预留退票审核中）。
--   4) 排除：t_payment 中存在 FLIGHT 流水且 pay_status 为退款中类（若当前库无此类状态，子查询恒为假）。
--   5) 幂等：已是 COMPLETED 的订单不会被选中。
--   6) 分批：每语句最多 500 行；请重复执行直至「影响行数」为 0，或包在存储过程/脚本循环中。
-- =============================================================================

-- 可选：对账用，执行 UPDATE 前先跑，记录预期笔数
-- SELECT COUNT(*) AS pending_complete
-- FROM t_flight_order o
-- INNER JOIN t_flight f ON f.flight_id = o.flight_id
-- WHERE o.order_status IN ('PAID', 'CHECKED_IN')
--   AND f.status = 1
--   AND f.arrive_time < NOW()
--   AND NOT (o.refund_reason IS NOT NULL AND o.refund_time IS NULL)
--   AND NOT EXISTS (
--     SELECT 1 FROM t_payment p
--     WHERE p.order_type = 'FLIGHT' AND p.order_id = o.order_id
--       AND UPPER(TRIM(p.pay_status)) IN ('REFUNDING', 'REFUND_PENDING', 'PART_REFUND')
--   );

UPDATE t_flight_order o
INNER JOIN (
  SELECT o2.order_id
  FROM t_flight_order o2
  INNER JOIN t_flight f2 ON f2.flight_id = o2.flight_id
  WHERE o2.order_status IN ('PAID', 'CHECKED_IN')
    AND f2.status = 1
    AND f2.arrive_time < NOW()
    AND NOT (o2.refund_reason IS NOT NULL AND o2.refund_time IS NULL)
    AND NOT EXISTS (
      SELECT 1 FROM t_payment p
      WHERE p.order_type = 'FLIGHT' AND p.order_id = o2.order_id
        AND UPPER(TRIM(p.pay_status)) IN ('REFUNDING', 'REFUND_PENDING', 'PART_REFUND')
    )
  ORDER BY o2.order_id ASC
  LIMIT 500
) pick ON pick.order_id = o.order_id
SET o.order_status = 'COMPLETED', o.update_time = NOW();

-- 执行后查看 ROWS 受影响行数（客户端会显示）。重复本 UPDATE 直至 0 行。
