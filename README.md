# Flight Reservation System

基于 Spring Boot 和 Vue 3 的机票预订系统毕设项目，包含旅客端与管理端。项目支持航班查询、订单与座位管理、值机及出行服务，并提供低价地图和运营管理页面。

> 本项目用于课程设计与学习演示。支付等流程为系统内的业务模拟，不应直接用于真实交易或生产环境。

## 功能概览

- 账户注册、登录、个人资料与乘机人管理
- 航班搜索、航班详情、座位预占、下单、支付状态模拟、退改与候补
- 值机、行李服务及特殊旅客服务
- 酒店、出行攻略、收藏与通知
- 低价地图、城市图片与航班价格展示
- 管理端仪表盘、航班和订单管理、基础数据维护、内容运营及操作日志
- OpenAPI / Swagger 接口文档

## 技术栈

- Java 17、Spring Boot 3.3、Maven
- MyBatis-Plus、MySQL、SpringDoc OpenAPI
- Vue 3、Vite、Vue Router、Pinia、Element Plus、ECharts

## 项目结构

```text
.
├── src/main/java/                 # Spring Boot 后端
├── src/main/resources/
│   ├── application.yml             # 后端配置
│   ├── flight/                     # Vue 前端
│   └── static/                     # 示例静态图片
├── src/test/                       # 自动化测试
├── sql/                            # 数据库结构与迁移脚本
├── docs/                           # 项目说明
├── pom.xml
└── mvnw.cmd
```

## 本地运行

### 环境要求

- JDK 17
- MySQL 8.x（SQL 结构脚本面向 MySQL；如使用其他版本，请先核对兼容性）
- Node.js 18+ 和 npm

### 1. 创建数据库

创建空数据库后导入结构脚本：

```sql
CREATE DATABASE trip_lite CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

然后在 MySQL 客户端执行 [`sql/trip_lite.sql`](sql/trip_lite.sql)。为保护原导出中的账户和个人信息，仓库脚本仅保留表结构，不包含原始业务数据。脚本含有 `DROP TABLE IF EXISTS`，请只在空的开发数据库中执行。

### 2. 配置数据库连接

在启动后端前设置环境变量。PowerShell 示例：

```powershell
$env:DB_HOST = "localhost"
$env:DB_PORT = "3306"
$env:DB_NAME = "trip_lite"
$env:DB_USERNAME = "root"
$env:DB_PASSWORD = "替换为你的本地数据库密码"
```

应用配置不会提供默认数据库密码。请勿将实际密码、地图密钥或其他凭据提交到 Git。

### 3. 启动后端

```powershell
.\mvnw.cmd spring-boot:run
```

后端默认监听 `http://localhost:8080`。Swagger UI 地址为 `http://localhost:8080/swagger`。

### 4. 启动前端

```powershell
cd src/main/resources/flight
npm install
npm run dev
```

Vite 开发服务器地址为 `http://localhost:5173`，`/api`、`/uploads` 和 `/jpg` 请求会代理到本地后端。

低价地图需要百度地图浏览器端 AK。在前端目录创建 `.env.development.local`：

```env
VITE_BAIDU_MAP_AK=你的百度地图AK
```

该文件已被 Git 忽略。未配置 AK 时，地图功能可能无法显示。

### 5. 构建前端与后端

```powershell
cd src/main/resources/flight
npm run build
cd ../../../../
.\mvnw.cmd package
```

前端构建产物位于 `src/main/resources/flight/dist/`，已由 `.gitignore` 排除；需要部署时先构建前端，再构建 Spring Boot 包。

## 数据与隐私

仓库不包含本地上传内容、数据库导出记录、论文原稿、个人 IDE 配置或构建产物。SQL 文件保留数据库定义，但不包含原始用户、管理员、订单或操作日志数据。请使用你自己的本地数据和凭据运行。

## 许可证

当前仓库未指定开源许可证。添加许可证前，请确认源代码、图片及第三方素材的授权情况。

