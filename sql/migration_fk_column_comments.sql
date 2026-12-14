-- ---------------------------------------------------------------------------
-- 为「已声明 FOREIGN KEY」的列统一补充列注释，格式：中文说明，FK—目标表名
-- 与 sql/trip_lite.sql 中 CREATE TABLE 的 COMMENT 保持一致。
--
-- 用法：
--   1) 在 Navicat / mysql 客户端中选中你的库，或修改下面 USE 的库名后整段执行。
--   2) 仅改注释，不改列类型/空值/默认值；不增删外键约束。
--   3) 若某列不存在（例如尚未执行机场列迁移），对应 ALTER 会失败，可删掉该行后重跑。
-- ---------------------------------------------------------------------------

USE `trip_lite`;

-- t_checkin
ALTER TABLE `t_checkin`
  MODIFY COLUMN `order_id` bigint(20) NOT NULL COMMENT '机票订单ID，FK—t_flight_order',
  MODIFY COLUMN `passenger_id` bigint(20) NOT NULL COMMENT '乘客ID，FK—t_passenger';

-- t_city_image
ALTER TABLE `t_city_image`
  MODIFY COLUMN `city_id` bigint(20) NOT NULL COMMENT '关联城市ID，FK—t_city';

-- t_flight（机场列在部分环境为可空，与 trip_lite 一致）
ALTER TABLE `t_flight`
  MODIFY COLUMN `departure_city_id` bigint(20) NOT NULL COMMENT '出发城市ID，FK—t_city',
  MODIFY COLUMN `departure_airport_id` bigint(20) NULL DEFAULT NULL COMMENT '起飞机场ID，FK—t_airport',
  MODIFY COLUMN `arrive_city_id` bigint(20) NOT NULL COMMENT '到达城市ID，FK—t_city',
  MODIFY COLUMN `arrive_airport_id` bigint(20) NULL DEFAULT NULL COMMENT '到达机场ID，FK—t_airport';

-- t_flight_order
ALTER TABLE `t_flight_order`
  MODIFY COLUMN `user_id` bigint(20) NOT NULL COMMENT '用户ID，FK—t_user',
  MODIFY COLUMN `flight_id` bigint(20) NOT NULL COMMENT '航班ID，FK—t_flight';

-- t_hotel
ALTER TABLE `t_hotel`
  MODIFY COLUMN `city_id` bigint(20) NOT NULL COMMENT '所属城市ID，FK—t_city';

-- t_hotel_image
ALTER TABLE `t_hotel_image`
  MODIFY COLUMN `hotel_id` bigint(20) NOT NULL COMMENT '关联酒店ID，FK—t_hotel';

-- t_passenger
ALTER TABLE `t_passenger`
  MODIFY COLUMN `user_id` bigint(20) NOT NULL COMMENT '所属用户ID，FK—t_user';

-- t_seat_hold（order_id 无 FK，本脚本不修改）
ALTER TABLE `t_seat_hold`
  MODIFY COLUMN `user_id` bigint(20) NOT NULL COMMENT '用户ID，FK—t_user',
  MODIFY COLUMN `flight_id` bigint(20) NOT NULL COMMENT '航班ID，FK—t_flight';

-- t_special_passenger_service
ALTER TABLE `t_special_passenger_service`
  MODIFY COLUMN `order_id` bigint(20) NOT NULL COMMENT '关联机票订单ID，FK—t_flight_order',
  MODIFY COLUMN `user_id` bigint(20) NOT NULL COMMENT '申请人ID，FK—t_user';

-- t_strategy
ALTER TABLE `t_strategy`
  MODIFY COLUMN `city_id` bigint(20) NOT NULL COMMENT '所属城市ID，FK—t_city';

-- t_strategy_collect
ALTER TABLE `t_strategy_collect`
  MODIFY COLUMN `user_id` bigint(20) NOT NULL COMMENT '用户ID，FK—t_user',
  MODIFY COLUMN `strategy_id` bigint(20) NOT NULL COMMENT '攻略ID，FK—t_strategy';

-- t_strategy_like
ALTER TABLE `t_strategy_like`
  MODIFY COLUMN `user_id` bigint(20) NOT NULL COMMENT '用户ID，FK—t_user',
  MODIFY COLUMN `strategy_id` bigint(20) NOT NULL COMMENT '攻略ID，FK—t_strategy';

-- t_waitlist
ALTER TABLE `t_waitlist`
  MODIFY COLUMN `user_id` bigint(20) NOT NULL COMMENT '用户ID，FK—t_user',
  MODIFY COLUMN `flight_id` bigint(20) NOT NULL COMMENT '航班ID，FK—t_flight';
