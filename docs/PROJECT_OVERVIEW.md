# 项目概览

## 应用组成

该仓库将 Spring Boot API 与 Vue 单页应用放在同一个 Maven 工程中。开发时前端由 Vite 在 5173 端口提供，API 由 Spring Boot 在 8080 端口提供；Vite 将 `/api`、`/uploads` 与 `/jpg` 转发给后端。构建后前端输出在 `flight/dist`，后端静态资源配置从该目录提供页面。

## 后端模块

后端代码位于 `src/main/java/org/example`，按业务领域组织，包括认证、航班、订单、值机、乘机人、酒店、攻略、地图、行李及管理端模块。持久层使用 MyBatis-Plus，数据库为 MySQL。

## 数据库

`sql/trip_lite.sql` 是经过隐私清理的结构脚本，不含原始 INSERT 数据。`sql/migration_*.sql` 是独立迁移脚本；执行迁移前应先备份数据库，并按项目当前版本检查适用性。其他一次性脚本或清理脚本应先阅读并确认目标库后再执行。

## 外部配置

数据库连接通过 `DB_HOST`、`DB_PORT`、`DB_NAME`、`DB_USERNAME` 和 `DB_PASSWORD` 提供。百度地图浏览器端密钥通过前端 `VITE_BAIDU_MAP_AK` 提供。凭据应通过本地环境变量或部署平台的密钥管理功能注入。
