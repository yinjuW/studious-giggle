-- ---------------------------------------------------------------------------
-- 航班值机策略列：AUTO 按时间窗自动；FORCE_OPEN / FORCE_CLOSED 为管理员覆盖。
--
-- 是否需要手工执行本文件？
-- * 使用本仓库 Spring Boot 启动时，会由 AdminSchemaBootstrap 对缺列库自动执行等价的
--   ALTER（JdbcSchemaDdl.ensureColumn），一般无需再手工跑本脚本。
-- * 若你的环境从不启动管理端/该 Bean，或 DBA 要求显式迁移、或从裸 SQL 初始化库，
--   可手工执行一次；若列已存在会报错 Duplicate column，忽略即可。
-- ---------------------------------------------------------------------------

ALTER TABLE `t_flight`
  ADD COLUMN `checkin_override` varchar(20) NOT NULL DEFAULT 'AUTO'
    COMMENT 'AUTO自动 FORCE_OPEN强制开放 FORCE_CLOSED强制关闭'
    AFTER `status`;
