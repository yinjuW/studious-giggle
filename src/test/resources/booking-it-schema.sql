-- 预订域集成测试专用：最小表结构与种子数据（与生产库字段对齐，供 JdbcTemplate / 业务 SQL 使用）
SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS t_payment;
DROP TABLE IF EXISTS t_flight_order;
DROP TABLE IF EXISTS t_seat_hold;
DROP TABLE IF EXISTS t_passenger;
DROP TABLE IF EXISTS t_flight;
DROP TABLE IF EXISTS t_airport;
DROP TABLE IF EXISTS t_admin_user;
DROP TABLE IF EXISTS t_user;
DROP TABLE IF EXISTS t_city;

SET FOREIGN_KEY_CHECKS = 1;

CREATE TABLE t_city (
  city_id BIGINT NOT NULL AUTO_INCREMENT,
  city_name VARCHAR(50) NOT NULL,
  city_code VARCHAR(10) NOT NULL,
  province_name VARCHAR(30) NOT NULL DEFAULT '',
  is_capital TINYINT NOT NULL DEFAULT 0,
  airport_list JSON NULL,
  longitude DECIMAL(10, 6) NULL,
  latitude DECIMAL(10, 6) NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (city_id),
  UNIQUE KEY uk_city_code (city_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO t_city (city_id, city_name, city_code, province_name, is_capital, airport_list, longitude, latitude)
VALUES (880001, '集成测A', 'ITA01', '测省', 0, NULL, 116.400000, 39.900000),
       (880002, '集成测B', 'ITB02', '测省', 0, NULL, 121.400000, 31.200000);

CREATE TABLE t_airport (
  airport_id BIGINT NOT NULL AUTO_INCREMENT,
  airport_name VARCHAR(100) NOT NULL,
  airport_code VARCHAR(10) NOT NULL,
  city_id BIGINT NOT NULL,
  airport_type VARCHAR(32) NOT NULL DEFAULT '民用机场',
  status TINYINT NOT NULL DEFAULT 1,
  remark VARCHAR(255) NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (airport_id),
  UNIQUE KEY uk_airport_code (airport_code),
  KEY idx_airport_city (city_id),
  CONSTRAINT fk_airport_city FOREIGN KEY (city_id) REFERENCES t_city (city_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO t_airport (airport_id, airport_name, airport_code, city_id, status)
VALUES (990001, '集成A机场', 'ITA', 880001, 1),
       (990002, '集成B机场', 'ITB', 880002, 1);

CREATE TABLE t_user (
  user_id BIGINT NOT NULL AUTO_INCREMENT,
  username VARCHAR(50) NOT NULL,
  real_name VARCHAR(50) NULL,
  nickname VARCHAR(50) NULL,
  phone VARCHAR(20) NOT NULL,
  email VARCHAR(100) NULL,
  id_card VARCHAR(30) NULL,
  gender TINYINT NULL DEFAULT 0,
  avatar VARCHAR(255) NULL,
  password_hash VARCHAR(100) NOT NULL,
  status TINYINT NOT NULL DEFAULT 1,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id),
  UNIQUE KEY uk_user_phone (phone),
  UNIQUE KEY uk_user_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO t_user (user_id, username, phone, password_hash, status)
VALUES (900001, 'it_booker', '18800009001', 'it_Passw0rd!', 1),
       (900002, 'it_peer', '18800009002', 'it_Passw0rd!', 1);

CREATE TABLE t_admin_user (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  role_code VARCHAR(32) NOT NULL DEFAULT 'OPERATOR',
  status TINYINT NOT NULL DEFAULT 1,
  create_time DATETIME NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE t_flight (
  flight_id BIGINT NOT NULL AUTO_INCREMENT,
  flight_no VARCHAR(20) NOT NULL,
  airline_name VARCHAR(50) NOT NULL DEFAULT '未命名航司',
  airline_logo VARCHAR(255) NULL,
  departure_city_id BIGINT NOT NULL,
  departure_airport_id BIGINT NULL,
  arrive_city_id BIGINT NOT NULL,
  arrive_airport_id BIGINT NULL,
  depart_time DATETIME NOT NULL,
  arrive_time DATETIME NOT NULL,
  flight_duration VARCHAR(20) NULL,
  base_price DECIMAL(10, 2) NOT NULL,
  fuel_fee DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
  airport_fee DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
  punctuality DECIMAL(5, 2) NOT NULL DEFAULT 0.00,
  total_seats INT NOT NULL DEFAULT 180,
  available_seats INT NOT NULL DEFAULT 180,
  cabin_types JSON NOT NULL,
  status TINYINT NOT NULL DEFAULT 1,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (flight_id),
  CONSTRAINT fk_flight_arrive_city FOREIGN KEY (arrive_city_id) REFERENCES t_city (city_id),
  CONSTRAINT fk_flight_depart_city FOREIGN KEY (departure_city_id) REFERENCES t_city (city_id),
  CONSTRAINT fk_flight_departure_airport FOREIGN KEY (departure_airport_id) REFERENCES t_airport (airport_id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_flight_arrive_airport FOREIGN KEY (arrive_airport_id) REFERENCES t_airport (airport_id) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO t_flight (
  flight_id, flight_no, airline_name, departure_city_id, arrive_city_id,
  depart_time, arrive_time, base_price, fuel_fee, airport_fee,
  punctuality, total_seats, available_seats, cabin_types, status
) VALUES (
  920001, 'IT9001', '集成航司', 880001, 880002,
  '2030-06-01 08:00:00', '2030-06-01 10:00:00',
  400.00, 50.00, 50.00,
  90.00, 180, 180, CAST('["ECONOMY","BUSINESS"]' AS JSON), 1
);

CREATE TABLE t_passenger (
  passenger_id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  passenger_name VARCHAR(50) NOT NULL,
  cert_type VARCHAR(20) NOT NULL DEFAULT 'ID_CARD',
  cert_no VARCHAR(50) NOT NULL,
  phone VARCHAR(20) NULL,
  gender TINYINT NULL DEFAULT 0,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (passenger_id),
  KEY idx_passenger_user (user_id),
  CONSTRAINT fk_passenger_user FOREIGN KEY (user_id) REFERENCES t_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO t_passenger (passenger_id, user_id, passenger_name, cert_no)
VALUES (910001, 900001, '集成乘客甲', '110101199001019001'),
       (910002, 900002, '集成乘客乙', '110101199001019002'),
       (910003, 900001, '集成乘客丙', '110101199002039003');

CREATE TABLE t_seat_hold (
  hold_id VARCHAR(64) NOT NULL,
  user_id BIGINT NOT NULL,
  flight_id BIGINT NOT NULL,
  seat_no VARCHAR(10) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'HELD',
  source_type VARCHAR(32) NOT NULL,
  expire_time DATETIME NOT NULL,
  order_id BIGINT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (hold_id),
  UNIQUE KEY uk_flight_seat (flight_id, seat_no),
  KEY idx_hold_user (user_id),
  CONSTRAINT fk_hold_flight FOREIGN KEY (flight_id) REFERENCES t_flight (flight_id) ON DELETE CASCADE,
  CONSTRAINT fk_hold_user FOREIGN KEY (user_id) REFERENCES t_user (user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE t_flight_order (
  order_id BIGINT NOT NULL AUTO_INCREMENT,
  order_no VARCHAR(40) NOT NULL,
  user_id BIGINT NOT NULL,
  flight_id BIGINT NOT NULL,
  cabin_type VARCHAR(20) NOT NULL,
  passenger_ids JSON NOT NULL,
  total_amount DECIMAL(10, 2) NOT NULL,
  order_status VARCHAR(20) NOT NULL,
  cancel_reason VARCHAR(100) NULL,
  refund_reason VARCHAR(100) NULL,
  pay_time DATETIME NULL,
  ticket_no VARCHAR(50) NULL,
  expire_time DATETIME NULL,
  refund_time DATETIME NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (order_id),
  UNIQUE KEY uk_flight_order_no (order_no),
  KEY idx_flight_order_user (user_id, order_status, create_time),
  CONSTRAINT fk_flight_order_flight FOREIGN KEY (flight_id) REFERENCES t_flight (flight_id),
  CONSTRAINT fk_flight_order_user FOREIGN KEY (user_id) REFERENCES t_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE t_payment (
  pay_id BIGINT NOT NULL AUTO_INCREMENT,
  pay_no VARCHAR(40) NOT NULL,
  order_type VARCHAR(20) NOT NULL,
  order_id BIGINT NOT NULL,
  pay_amount DECIMAL(10, 2) NOT NULL,
  pay_type VARCHAR(20) NOT NULL,
  pay_status VARCHAR(20) NOT NULL,
  callback_payload JSON NULL,
  pay_time DATETIME NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (pay_id),
  UNIQUE KEY uk_payment_no (pay_no),
  KEY idx_payment_order (order_type, order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
