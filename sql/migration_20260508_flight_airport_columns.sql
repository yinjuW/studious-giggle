-- ---------------------------------------------------------------------------
-- 航班起降机场列 + 外键：departure_airport_id / arrive_airport_id → t_airport(airport_id)
-- 列名 arrive_airport_id 与 AdminMasterDataService.deleteAirport 占用检查一致。
--
-- 外键策略：ON DELETE RESTRICT（有航班引用时不可删机场）、ON UPDATE CASCADE。
-- 可空：未细化到具体机场的航班 departure_airport_id / arrive_airport_id 可为 NULL。
--
-- 是否手工执行？
-- * 正常启动 Spring Boot 时，AdminSchemaBootstrap 会通过 ensureColumn / ensureForeignKey 自动补全。
-- * 若列已存在：第一段 ALTER 会报 Duplicate column，可忽略后从「外键」段开始执行。
-- * 若外键已存在：ADD CONSTRAINT 会报 Duplicate，忽略即可。
-- * 若存在悬空非 NULL 机场 ID（t_airport 中无对应行），添加外键会失败，需先修正数据：
--     UPDATE t_flight SET departure_airport_id=NULL WHERE departure_airport_id IS NOT NULL
--       AND departure_airport_id NOT IN (SELECT airport_id FROM t_airport);
--     （对 arrive_airport_id 同理；MySQL 8 可用子查询或临时表，视版本调整写法）
-- ---------------------------------------------------------------------------

ALTER TABLE `t_flight`
  ADD COLUMN `departure_airport_id` bigint NULL DEFAULT NULL
    COMMENT '起飞机场ID，FK—t_airport'
    AFTER `departure_city_id`;

ALTER TABLE `t_flight`
  ADD COLUMN `arrive_airport_id` bigint NULL DEFAULT NULL
    COMMENT '到达机场ID，FK—t_airport'
    AFTER `arrive_city_id`;

ALTER TABLE `t_flight`
  ADD CONSTRAINT `fk_flight_departure_airport`
    FOREIGN KEY (`departure_airport_id`) REFERENCES `t_airport` (`airport_id`)
    ON DELETE RESTRICT
    ON UPDATE CASCADE;

ALTER TABLE `t_flight`
  ADD CONSTRAINT `fk_flight_arrive_airport`
    FOREIGN KEY (`arrive_airport_id`) REFERENCES `t_airport` (`airport_id`)
    ON DELETE RESTRICT
    ON UPDATE CASCADE;
