/*
 Navicat Premium Dump SQL


 Target Server Type    : MySQL
 Target Server Version : 50723 (5.7.23-log)
 File Encoding         : 65001

 Date: 10/05/2026 11:07:30
*/

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------
-- Table structure for t_ad
-- ----------------------------
DROP TABLE IF EXISTS `t_ad`;
CREATE TABLE `t_ad`  (
  `ad_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '广告ID',
  `ad_type` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '广告类型：MAIN-主广告 RIGHT-右侧推荐',
  `title` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '' COMMENT '广告标题',
  `image_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '广告图片URL',
  `link_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '' COMMENT '跳转链接',
  `sort` int(11) NOT NULL DEFAULT 0 COMMENT '排序',
  `status` tinyint(1) NOT NULL DEFAULT 1 COMMENT '状态：1-有效 0-无效',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`ad_id`) USING BTREE,
  INDEX `idx_ad_type_status`(`ad_type`, `status`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 5 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '广告表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_ad
-- ----------------------------

-- ----------------------------
-- Table structure for t_admin_action_log
-- ----------------------------
DROP TABLE IF EXISTS `t_admin_action_log`;
CREATE TABLE `t_admin_action_log`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `username` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL,
  `admin_role` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `module_key` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `request_method` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `request_path` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `detail` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `ip_address` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `create_time` datetime NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 3140 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_admin_action_log
-- ----------------------------

-- ----------------------------
-- Table structure for t_admin_permission
-- ----------------------------
DROP TABLE IF EXISTS `t_admin_permission`;
CREATE TABLE `t_admin_permission`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
  `role_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '后台角色编码：SUPER_ADMIN/OPERATOR/VIEWER，与 t_admin_user.role_code 一致',
  `module_key` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '管理端功能模块键，与前端侧栏 permissionKey、拦截器路由映射一致（如 flight_manage、order_manage）',
  `can_access` tinyint(4) NOT NULL DEFAULT 0 COMMENT '是否允许访问该模块：1-可访问 0-禁止；保存权限矩阵时更新',
  `create_time` datetime NULL DEFAULT CURRENT_TIMESTAMP COMMENT '首次写入该角色-模块行的时间',
  `update_time` datetime NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最近一次修改 can_access 或整行刷新的时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_role_module`(`role_code`, `module_key`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 195 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '管理端角色-模块访问权限矩阵' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_admin_permission
-- ----------------------------

-- ----------------------------
-- Table structure for t_admin_user
-- ----------------------------
DROP TABLE IF EXISTS `t_admin_user`;
CREATE TABLE `t_admin_user`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键，自增',
  `user_id` bigint(20) NOT NULL COMMENT '关联前台用户ID，FK—t_user.user_id；每名管理员对应唯一一行',
  `role_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'OPERATOR' COMMENT '后台角色编码：SUPER_ADMIN/OPERATOR/VIEWER；与 t_admin_permission.role_code 对应',
  `status` tinyint(4) NOT NULL DEFAULT 1 COMMENT '管理员身份是否有效：1-启用 0-禁用；禁用后不可登录管理端',
  `create_time` datetime NULL DEFAULT CURRENT_TIMESTAMP COMMENT '绑定为管理员的时间',
  `update_time` datetime NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '角色或状态等字段最后更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `user_id`(`user_id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 4 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '管理员身份扩展表：t_user 与后台角色的绑定' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_admin_user
-- ----------------------------

-- ----------------------------
-- Table structure for t_airport
-- ----------------------------
DROP TABLE IF EXISTS `t_airport`;
CREATE TABLE `t_airport`  (
  `airport_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '机场ID',
  `province_name` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '省份/自治区/直辖市',
  `city_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '所属城市',
  `city_id` bigint(20) NULL DEFAULT NULL COMMENT '关联城市ID',
  `airport_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT '民用机场' COMMENT '机场类型',
  `airport_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '机场名称',
  `airport_code` varchar(10) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'IATA/机场三字码',
  `status` tinyint(4) NOT NULL DEFAULT 1 COMMENT '状态：1-有效 0-无效',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`airport_id`) USING BTREE,
  UNIQUE INDEX `uk_airport_city_code`(`city_name`, `airport_code`) USING BTREE,
  INDEX `idx_airport_city`(`city_name`, `status`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 135 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '机场基础信息表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_airport
-- ----------------------------

-- ----------------------------
-- Table structure for t_baggage_service
-- ----------------------------
DROP TABLE IF EXISTS `t_baggage_service`;
CREATE TABLE `t_baggage_service`  (
  `baggage_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '额外行李服务ID',
  `apply_no` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '申请单号',
  `order_id` bigint(20) NOT NULL COMMENT '机票订单ID',
  `user_id` bigint(20) NOT NULL COMMENT '用户ID',
  `flight_id` bigint(20) NOT NULL COMMENT '航班ID',
  `package_code` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '套餐编码',
  `package_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '套餐名称',
  `baggage_weight` decimal(6, 2) NOT NULL COMMENT '托运重量(kg)',
  `package_price` decimal(10, 2) NOT NULL COMMENT '套餐价格',
  `total_amount` decimal(10, 2) NOT NULL COMMENT '应付金额',
  `is_oversize` tinyint(4) NOT NULL DEFAULT 0 COMMENT '大件标识：1-大件 0-普通',
  `size_desc` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '行李规格说明',
  `service_status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'APPLIED' COMMENT '服务状态',
  `contact_phone` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '联系电话',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`baggage_id`) USING BTREE,
  UNIQUE INDEX `uk_baggage_apply_no`(`apply_no`) USING BTREE,
  INDEX `idx_baggage_user_order`(`user_id`, `order_id`) USING BTREE,
  INDEX `idx_baggage_flight`(`flight_id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 6 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '额外行李托运服务表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_baggage_service
-- ----------------------------

-- ----------------------------
-- Table structure for t_checkin
-- ----------------------------
DROP TABLE IF EXISTS `t_checkin`;
CREATE TABLE `t_checkin`  (
  `checkin_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '值机ID',
  `order_id` bigint(20) NOT NULL COMMENT '机票订单ID，FK—t_flight_order',
  `passenger_id` bigint(20) NOT NULL COMMENT '乘客ID，FK—t_passenger',
  `seat_no` varchar(10) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '座位号（如35A）',
  `boarding_pass_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '电子登机牌URL',
  `gate_no` varchar(10) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '登机口号',
  `checkin_status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'CHECKED' COMMENT '值机状态：CHECKED-已值机 CANCELLED-已取消',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '值机时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`checkin_id`) USING BTREE,
  UNIQUE INDEX `uk_checkin_order_passenger`(`order_id`, `passenger_id`) USING BTREE,
  INDEX `idx_checkin_order`(`order_id`, `checkin_status`) USING BTREE,
  INDEX `fk_checkin_passenger`(`passenger_id`) USING BTREE,
  CONSTRAINT `fk_checkin_order` FOREIGN KEY (`order_id`) REFERENCES `t_flight_order` (`order_id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `fk_checkin_passenger` FOREIGN KEY (`passenger_id`) REFERENCES `t_passenger` (`passenger_id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 5 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '机票值机表' ROW_FORMAT = DYNAMIC;

-- ----------------------------
-- Records of t_checkin
-- ----------------------------

-- ----------------------------
-- Table structure for t_city
-- ----------------------------
DROP TABLE IF EXISTS `t_city`;
CREATE TABLE `t_city`  (
  `city_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '城市ID',
  `city_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '城市名称',
  `city_code` varchar(10) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '城市编码',
  `province_name` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT '' COMMENT '省份名称',
  `is_capital` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否省会/直辖市',
  `airport_list` json NULL COMMENT '关联机场列表',
  `longitude` decimal(10, 6) NULL DEFAULT NULL COMMENT '经度',
  `latitude` decimal(10, 6) NULL DEFAULT NULL COMMENT '纬度',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`city_id`) USING BTREE,
  UNIQUE INDEX `uk_city_code`(`city_code`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 132 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '城市基础信息表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_city
-- ----------------------------

-- ----------------------------
-- Table structure for t_city_image
-- ----------------------------
DROP TABLE IF EXISTS `t_city_image`;
CREATE TABLE `t_city_image`  (
  `image_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '城市图片ID',
  `city_id` bigint(20) NOT NULL COMMENT '关联城市ID，FK—t_city',
  `title` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '' COMMENT '图片标题',
  `image_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '图片URL',
  `source_type` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'CITY' COMMENT '来源类型：CITY/STRATEGY/HOTEL',
  `is_main` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否主图',
  `sort` int(11) NOT NULL DEFAULT 0 COMMENT '排序值',
  `status` tinyint(1) NOT NULL DEFAULT 1 COMMENT '状态：1启用0禁用',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`image_id`) USING BTREE,
  INDEX `idx_city_status`(`city_id`, `status`, `is_main`, `sort`) USING BTREE,
  CONSTRAINT `fk_city_image_city` FOREIGN KEY (`city_id`) REFERENCES `t_city` (`city_id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 130 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '城市风景图片表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_city_image
-- ----------------------------

-- ----------------------------
-- Table structure for t_flight
-- ----------------------------
DROP TABLE IF EXISTS `t_flight`;
CREATE TABLE `t_flight`  (
  `flight_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '航班ID',
  `flight_no` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '航班号',
  `airline_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT '未命名航司' COMMENT '航空公司名称',
  `airline_logo` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '航空公司Logo URL',
  `departure_city_id` bigint(20) NOT NULL COMMENT '出发城市ID，FK—t_city',
  `departure_airport_id` bigint(20) NULL DEFAULT NULL COMMENT '起飞机场ID，FK—t_airport',
  `arrive_city_id` bigint(20) NOT NULL COMMENT '到达城市ID，FK—t_city',
  `arrive_airport_id` bigint(20) NULL DEFAULT NULL COMMENT '到达机场ID，FK—t_airport',
  `depart_time` datetime NOT NULL COMMENT '起飞时间',
  `arrive_time` datetime NOT NULL COMMENT '降落时间',
  `flight_duration` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '飞行时长，如2h30m',
  `base_price` decimal(10, 2) NOT NULL COMMENT '基础票价',
  `fuel_fee` decimal(10, 2) NOT NULL DEFAULT 0.00 COMMENT '燃油附加费',
  `airport_fee` decimal(10, 2) NOT NULL DEFAULT 0.00 COMMENT '机场建设费',
  `punctuality` decimal(5, 2) NOT NULL DEFAULT 0.00 COMMENT '准点率(%)',
  `total_seats` int(11) NOT NULL DEFAULT 180 COMMENT '航班总座位数',
  `available_seats` int(11) NOT NULL DEFAULT 180 COMMENT '剩余可用座位数',
  `cabin_types` json NOT NULL COMMENT '支持舱位类型',
  `status` tinyint(4) NOT NULL DEFAULT 1 COMMENT '状态：1-有效 0-无效',
  `checkin_override` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'AUTO' COMMENT 'AUTO自动 FORCE_OPEN强制开放 FORCE_CLOSED强制关闭',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`flight_id`) USING BTREE,
  INDEX `idx_flight_query`(`departure_city_id`, `arrive_city_id`, `depart_time`) USING BTREE,
  INDEX `idx_flight_no`(`flight_no`) USING BTREE,
  INDEX `fk_flight_arrive_city`(`arrive_city_id`) USING BTREE,
  INDEX `idx_low_price_map`(`departure_city_id`, `status`, `depart_time`, `arrive_city_id`, `base_price`) USING BTREE,
  INDEX `fk_flight_departure_airport`(`departure_airport_id`) USING BTREE,
  INDEX `fk_flight_arrive_airport`(`arrive_airport_id`) USING BTREE,
  CONSTRAINT `fk_flight_arrive_airport` FOREIGN KEY (`arrive_airport_id`) REFERENCES `t_airport` (`airport_id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_flight_arrive_city` FOREIGN KEY (`arrive_city_id`) REFERENCES `t_city` (`city_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_flight_depart_city` FOREIGN KEY (`departure_city_id`) REFERENCES `t_city` (`city_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_flight_departure_airport` FOREIGN KEY (`departure_airport_id`) REFERENCES `t_airport` (`airport_id`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE = InnoDB AUTO_INCREMENT = 2108 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '航班信息表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_flight
-- ----------------------------

-- ----------------------------
-- Table structure for t_flight_order
-- ----------------------------
DROP TABLE IF EXISTS `t_flight_order`;
CREATE TABLE `t_flight_order`  (
  `order_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '订单ID',
  `order_no` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '订单编号',
  `user_id` bigint(20) NOT NULL COMMENT '用户ID，FK—t_user',
  `flight_id` bigint(20) NOT NULL COMMENT '航班ID，FK—t_flight',
  `cabin_type` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '舱位类型',
  `passenger_ids` json NOT NULL COMMENT '乘客ID列表',
  `total_amount` decimal(10, 2) NOT NULL COMMENT '订单总金额',
  `order_status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '订单状态',
  `cancel_reason` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '订单取消原因',
  `refund_reason` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '退票原因',
  `pay_time` datetime NULL DEFAULT NULL COMMENT '支付时间',
  `ticket_no` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '电子客票号',
  `expire_time` datetime NULL DEFAULT NULL COMMENT '订单支付过期时间',
  `refund_time` datetime NULL DEFAULT NULL COMMENT '退款时间',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`order_id`) USING BTREE,
  UNIQUE INDEX `uk_flight_order_no`(`order_no`) USING BTREE,
  INDEX `idx_flight_order_user`(`user_id`, `order_status`, `create_time`) USING BTREE,
  INDEX `idx_flight_order_flight`(`flight_id`) USING BTREE,
  CONSTRAINT `fk_flight_order_flight` FOREIGN KEY (`flight_id`) REFERENCES `t_flight` (`flight_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_flight_order_user` FOREIGN KEY (`user_id`) REFERENCES `t_user` (`user_id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 20 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '机票订单表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_flight_order
-- ----------------------------

-- ----------------------------
-- Table structure for t_hotel
-- ----------------------------
DROP TABLE IF EXISTS `t_hotel`;
CREATE TABLE `t_hotel`  (
  `hotel_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '酒店ID',
  `hotel_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '酒店名称',
  `city_id` bigint(20) NOT NULL COMMENT '所属城市ID，FK—t_city',
  `address` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '酒店地址',
  `price` decimal(10, 2) NOT NULL COMMENT '基础房价',
  `star_level` int(11) NOT NULL COMMENT '酒店星级(1-5)',
  `score` decimal(3, 2) NOT NULL DEFAULT 0.00 COMMENT '评分(如4.70)',
  `comment_count` int(11) NOT NULL DEFAULT 0 COMMENT '点评数',
  `status` tinyint(4) NOT NULL DEFAULT 1 COMMENT '状态：1-有效 0-无效',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`hotel_id`) USING BTREE,
  INDEX `idx_hotel_city`(`city_id`, `price`, `star_level`) USING BTREE,
  CONSTRAINT `fk_hotel_city` FOREIGN KEY (`city_id`) REFERENCES `t_city` (`city_id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 8 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '酒店信息表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_hotel
-- ----------------------------

-- ----------------------------
-- Table structure for t_hotel_image
-- ----------------------------
DROP TABLE IF EXISTS `t_hotel_image`;
CREATE TABLE `t_hotel_image`  (
  `image_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '图片ID',
  `hotel_id` bigint(20) NOT NULL COMMENT '关联酒店ID，FK—t_hotel',
  `image_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '图片URL',
  `is_main` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否主图：1-是 0-否',
  `sort` int(11) NOT NULL DEFAULT 0 COMMENT '排序',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`image_id`) USING BTREE,
  INDEX `idx_hotel_id`(`hotel_id`) USING BTREE,
  CONSTRAINT `fk_image_hotel` FOREIGN KEY (`hotel_id`) REFERENCES `t_hotel` (`hotel_id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 8 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '酒店图片表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_hotel_image
-- ----------------------------

-- ----------------------------
-- Table structure for t_passenger
-- ----------------------------
DROP TABLE IF EXISTS `t_passenger`;
CREATE TABLE `t_passenger`  (
  `passenger_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '乘客ID',
  `user_id` bigint(20) NOT NULL COMMENT '所属用户ID，FK—t_user',
  `passenger_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '乘客姓名',
  `cert_type` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'ID_CARD' COMMENT '证件类型：ID_CARD-身份证',
  `cert_no` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '证件号码',
  `phone` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '乘客手机号',
  `gender` tinyint(4) NULL DEFAULT 0 COMMENT '性别：1-男 2-女 0-保密',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`passenger_id`) USING BTREE,
  INDEX `idx_passenger_user`(`user_id`) USING BTREE,
  CONSTRAINT `fk_passenger_user` FOREIGN KEY (`user_id`) REFERENCES `t_user` (`user_id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 11 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '乘客信息表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_passenger
-- ----------------------------

-- ----------------------------
-- Table structure for t_payment
-- ----------------------------
DROP TABLE IF EXISTS `t_payment`;
CREATE TABLE `t_payment`  (
  `pay_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '支付记录ID',
  `pay_no` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '支付单号',
  `order_type` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '订单类型：FLIGHT-机票',
  `order_id` bigint(20) NOT NULL COMMENT '关联订单ID',
  `pay_amount` decimal(10, 2) NOT NULL COMMENT '支付金额',
  `pay_type` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '支付方式：ALIPAY-支付宝 WECHAT-微信',
  `pay_status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '支付状态：SUCCESS-成功 FAIL-失败 PENDING-待支付',
  `callback_payload` json NULL COMMENT '支付回调参数',
  `pay_time` datetime NULL DEFAULT NULL COMMENT '支付时间',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`pay_id`) USING BTREE,
  UNIQUE INDEX `uk_payment_no`(`pay_no`) USING BTREE,
  INDEX `idx_payment_order`(`order_type`, `order_id`) USING BTREE,
  INDEX `idx_payment_status`(`pay_status`, `create_time`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 17 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '支付记录表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_payment
-- ----------------------------

-- ----------------------------
-- Table structure for t_seat_hold
-- ----------------------------
DROP TABLE IF EXISTS `t_seat_hold`;
CREATE TABLE `t_seat_hold`  (
  `hold_id` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '锁座ID（建议用UUID）',
  `user_id` bigint(20) NOT NULL COMMENT '用户ID，FK—t_user',
  `flight_id` bigint(20) NOT NULL COMMENT '航班ID，FK—t_flight',
  `seat_no` varchar(10) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '座位号（如35A）',
  `status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'HELD' COMMENT '锁座状态：HELD-已锁定 CONFIRMED-已确认（下单） RELEASED-已释放 EXPIRED-已过期',
  `source_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '锁座来源：SELF_ORDER-自主下单 WAITLIST_PROMOTION-候补晋升 CHECKIN_CHANGE-值机换座',
  `expire_time` datetime NOT NULL COMMENT '锁过期时间（如锁定后10分钟）',
  `order_id` bigint(20) NULL DEFAULT NULL COMMENT '关联订单ID（t_flight_order.order_id）',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`hold_id`) USING BTREE,
  UNIQUE INDEX `uk_flight_seat`(`flight_id`, `seat_no`) USING BTREE,
  INDEX `idx_hold_user`(`user_id`) USING BTREE,
  INDEX `idx_hold_flight_status`(`flight_id`, `status`) USING BTREE,
  INDEX `idx_hold_expire`(`status`, `expire_time`) USING BTREE,
  CONSTRAINT `fk_hold_flight` FOREIGN KEY (`flight_id`) REFERENCES `t_flight` (`flight_id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `fk_hold_user` FOREIGN KEY (`user_id`) REFERENCES `t_user` (`user_id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '锁座表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_seat_hold
-- ----------------------------

-- ----------------------------
-- Table structure for t_special_passenger_service
-- ----------------------------
DROP TABLE IF EXISTS `t_special_passenger_service`;
CREATE TABLE `t_special_passenger_service`  (
  `service_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '申请ID',
  `service_no` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '申请单号',
  `order_id` bigint(20) NOT NULL COMMENT '关联机票订单ID，FK—t_flight_order',
  `user_id` bigint(20) NOT NULL COMMENT '申请人ID，FK—t_user',
  `service_type` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '服务类型',
  `passenger_info` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '旅客信息(JSON/文本)',
  `service_requirement` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL COMMENT '特殊需求说明',
  `material_urls` json NULL COMMENT '证明材料URL数组',
  `status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED/CANCELLED',
  `audit_opinion` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '审核意见',
  `audit_user_id` bigint(20) NULL DEFAULT NULL COMMENT '审核管理员ID',
  `apply_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '申请时间',
  `audit_time` datetime NULL DEFAULT NULL COMMENT '审核时间',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`service_id`) USING BTREE,
  UNIQUE INDEX `uk_special_service_no`(`service_no`) USING BTREE,
  INDEX `idx_special_service_order`(`order_id`) USING BTREE,
  INDEX `idx_special_service_user`(`user_id`) USING BTREE,
  INDEX `idx_special_service_status`(`status`) USING BTREE,
  INDEX `idx_special_service_type`(`service_type`) USING BTREE,
  CONSTRAINT `fk_special_service_order` FOREIGN KEY (`order_id`) REFERENCES `t_flight_order` (`order_id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `fk_special_service_user` FOREIGN KEY (`user_id`) REFERENCES `t_user` (`user_id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 6 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '特殊旅客服务申请表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_special_passenger_service
-- ----------------------------

-- ----------------------------
-- Table structure for t_strategy
-- ----------------------------
DROP TABLE IF EXISTS `t_strategy`;
CREATE TABLE `t_strategy`  (
  `strategy_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '攻略ID',
  `city_id` bigint(20) NOT NULL COMMENT '所属城市ID，FK—t_city',
  `title` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '攻略标题',
  `content` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '攻略内容',
  `cover_image_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '攻略封面图URL',
  `city_hotel_ids` json NULL COMMENT '关联酒店ID列表（仅展示）',
  `type` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '攻略类型',
  `view_count` int(11) NOT NULL DEFAULT 0 COMMENT '浏览量',
  `status` tinyint(4) NOT NULL DEFAULT 1 COMMENT '状态：1-有效 0-无效',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`strategy_id`) USING BTREE,
  INDEX `idx_strategy_city`(`city_id`, `type`, `create_time`) USING BTREE,
  CONSTRAINT `fk_strategy_city` FOREIGN KEY (`city_id`) REFERENCES `t_city` (`city_id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 13 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '旅游攻略表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_strategy
-- ----------------------------

-- ----------------------------
-- Table structure for t_strategy_collect
-- ----------------------------
DROP TABLE IF EXISTS `t_strategy_collect`;
CREATE TABLE `t_strategy_collect`  (
  `collect_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '收藏ID',
  `user_id` bigint(20) NOT NULL COMMENT '用户ID，FK—t_user',
  `strategy_id` bigint(20) NOT NULL COMMENT '攻略ID，FK—t_strategy',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
  PRIMARY KEY (`collect_id`) USING BTREE,
  UNIQUE INDEX `uk_collect_user_strategy`(`user_id`, `strategy_id`) USING BTREE,
  INDEX `idx_collect_strategy`(`strategy_id`) USING BTREE,
  CONSTRAINT `fk_collect_strategy` FOREIGN KEY (`strategy_id`) REFERENCES `t_strategy` (`strategy_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_collect_user` FOREIGN KEY (`user_id`) REFERENCES `t_user` (`user_id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 4 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '攻略收藏表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_strategy_collect
-- ----------------------------

-- ----------------------------
-- Table structure for t_strategy_like
-- ----------------------------
DROP TABLE IF EXISTS `t_strategy_like`;
CREATE TABLE `t_strategy_like`  (
  `like_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '点赞ID',
  `user_id` bigint(20) NOT NULL COMMENT '用户ID，FK—t_user',
  `strategy_id` bigint(20) NOT NULL COMMENT '攻略ID，FK—t_strategy',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '点赞时间',
  PRIMARY KEY (`like_id`) USING BTREE,
  UNIQUE INDEX `uk_like_user_strategy`(`user_id`, `strategy_id`) USING BTREE,
  INDEX `idx_like_strategy`(`strategy_id`) USING BTREE,
  CONSTRAINT `fk_like_strategy` FOREIGN KEY (`strategy_id`) REFERENCES `t_strategy` (`strategy_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_like_user` FOREIGN KEY (`user_id`) REFERENCES `t_user` (`user_id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 6 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '攻略点赞表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_strategy_like
-- ----------------------------

-- ----------------------------
-- Table structure for t_user
-- ----------------------------
DROP TABLE IF EXISTS `t_user`;
CREATE TABLE `t_user`  (
  `user_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '用户ID',
  `username` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '用户名',
  `real_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `nickname` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '昵称',
  `phone` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '手机号',
  `email` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `id_card` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '身份证号',
  `gender` tinyint(4) NULL DEFAULT 0 COMMENT '性别：1-男 2-女 0-保密',
  `avatar` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '头像URL',
  `password_hash` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '密码哈希值',
  `status` tinyint(4) NOT NULL DEFAULT 1 COMMENT '状态：1-正常 0-禁用',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`user_id`) USING BTREE,
  UNIQUE INDEX `uk_user_phone`(`phone`) USING BTREE,
  UNIQUE INDEX `uk_user_username`(`username`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1848 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '用户信息表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_user
-- ----------------------------

-- ----------------------------
-- Table structure for t_user_message
-- ----------------------------
DROP TABLE IF EXISTS `t_user_message`;
CREATE TABLE `t_user_message`  (
  `message_id` bigint(20) NOT NULL AUTO_INCREMENT,
  `user_id` bigint(20) NOT NULL,
  `title` varchar(120) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL,
  `content` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL,
  `message_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'SYSTEM',
  `related_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `related_id` bigint(20) NULL DEFAULT NULL,
  `is_read` tinyint(4) NOT NULL DEFAULT 0,
  `create_time` datetime NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`message_id`) USING BTREE,
  INDEX `idx_user_msg_user`(`user_id`) USING BTREE,
  INDEX `idx_user_msg_type`(`message_type`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 2 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of t_user_message
-- ----------------------------

-- ----------------------------
-- Table structure for t_waitlist
-- ----------------------------
DROP TABLE IF EXISTS `t_waitlist`;
CREATE TABLE `t_waitlist`  (
  `waitlist_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '候补ID',
  `user_id` bigint(20) NOT NULL COMMENT '用户ID，FK—t_user',
  `flight_id` bigint(20) NOT NULL COMMENT '航班ID，FK—t_flight',
  `priority` int(11) NOT NULL DEFAULT 0 COMMENT '候补优先级（数字越小越靠前，按创建时间自动赋值）',
  `waitlist_status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'PENDING' COMMENT '候补状态：PENDING-待候补 SUCCESS-已成功 CANCELLED-已取消',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`waitlist_id`) USING BTREE,
  UNIQUE INDEX `uk_waitlist_user_flight`(`user_id`, `flight_id`) USING BTREE,
  INDEX `idx_waitlist_flight_status`(`flight_id`, `waitlist_status`) USING BTREE,
  CONSTRAINT `fk_waitlist_flight` FOREIGN KEY (`flight_id`) REFERENCES `t_flight` (`flight_id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `fk_waitlist_user` FOREIGN KEY (`user_id`) REFERENCES `t_user` (`user_id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 4 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '航班候补表' ROW_FORMAT = DYNAMIC;

-- ----------------------------
-- Records of t_waitlist
-- ----------------------------

SET FOREIGN_KEY_CHECKS = 1;
