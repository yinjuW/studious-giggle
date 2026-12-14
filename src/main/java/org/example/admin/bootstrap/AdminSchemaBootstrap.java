package org.example.admin.bootstrap;

import org.example.admin.support.JdbcSchemaDdl;
import org.springframework.context.annotation.DependsOn;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 管理端相关扩展表结构的启动期自检与补全：与具体业务 SQL 解耦，避免堆在 {@link org.example.admin.AdminService} 构造逻辑中。
 * <p>
 * 在 {@link org.example.admin.auth.AdminAuthPermissionService} 完成鉴权表初始化之后再执行，保证启动顺序可预期。
 */
@Component
@DependsOn("adminAuthPermissionService")
public class AdminSchemaBootstrap {

    private final JdbcTemplate jdbcTemplate;

    public AdminSchemaBootstrap(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        ensureBusinessExtensionTables();
    }

    private void ensureBusinessExtensionTables() {
        jdbcTemplate.execute(
            "create table if not exists t_special_passenger_service ("
                + "service_id bigint primary key auto_increment,"
                + "service_no varchar(40) not null unique,"
                + "order_id bigint not null,"
                + "user_id bigint not null,"
                + "service_type varchar(64) not null,"
                + "passenger_info text,"
                + "service_requirement text,"
                + "material_urls json,"
                + "status varchar(20) not null default 'PENDING',"
                + "audit_opinion varchar(255),"
                + "audit_user_id bigint,"
                + "apply_time datetime not null default current_timestamp,"
                + "audit_time datetime,"
                + "create_time datetime default current_timestamp,"
                + "update_time datetime default current_timestamp on update current_timestamp,"
                + "key idx_special_service_order(order_id),"
                + "key idx_special_service_user(user_id),"
                + "key idx_special_service_status(status)"
                + ")"
        );
        jdbcTemplate.execute(
            "create table if not exists t_airport ("
                + "airport_id bigint primary key auto_increment,"
                + "airport_name varchar(100) not null,"
                + "airport_code varchar(10) not null,"
                + "city_id bigint not null,"
                + "airport_type varchar(32) not null default '民用机场',"
                + "status tinyint not null default 1,"
                + "remark varchar(255),"
                + "create_time datetime default current_timestamp,"
                + "update_time datetime default current_timestamp on update current_timestamp,"
                + "unique key uk_airport_code(airport_code),"
                + "key idx_airport_city(city_id)"
                + ")"
        );
        JdbcSchemaDdl.ensureColumn(jdbcTemplate, "t_airport", "airport_type", "alter table t_airport add column airport_type varchar(32) not null default '民用机场' after city_id");
        JdbcSchemaDdl.ensureColumn(jdbcTemplate, "t_airport", "remark", "alter table t_airport add column remark varchar(255) null after status");
        JdbcSchemaDdl.ensureColumn(jdbcTemplate, "t_user", "real_name", "alter table t_user add column real_name varchar(50) null after username");
        JdbcSchemaDdl.ensureColumn(jdbcTemplate, "t_user", "email", "alter table t_user add column email varchar(100) null after phone");
        JdbcSchemaDdl.ensureColumn(jdbcTemplate, "t_user", "gender", "alter table t_user add column gender tinyint null default 0 comment '性别：1-男 2-女 0-保密' after id_card");
        JdbcSchemaDdl.ensureColumn(jdbcTemplate, "t_passenger", "gender", "alter table t_passenger add column gender tinyint null default 0 comment '性别：1-男 2-女 0-保密' after phone");
        JdbcSchemaDdl.ensureColumn(
            jdbcTemplate,
            "t_flight",
            "checkin_override",
            "alter table t_flight add column checkin_override varchar(20) not null default 'AUTO' "
                + "comment 'AUTO自动 FORCE_OPEN强制开放 FORCE_CLOSED强制关闭' after status"
        );
        // 起降机场：可空，外键指向 t_airport；列名 arrive_airport_id 与 deleteAirport 占用检查一致
        JdbcSchemaDdl.ensureColumn(
            jdbcTemplate,
            "t_flight",
            "departure_airport_id",
            "alter table t_flight add column departure_airport_id bigint null comment '起飞机场ID，FK—t_airport' after departure_city_id"
        );
        JdbcSchemaDdl.ensureColumn(
            jdbcTemplate,
            "t_flight",
            "arrive_airport_id",
            "alter table t_flight add column arrive_airport_id bigint null comment '到达机场ID，FK—t_airport' after arrive_city_id"
        );
        JdbcSchemaDdl.ensureForeignKey(
            jdbcTemplate,
            "t_flight",
            "fk_flight_departure_airport",
            "alter table t_flight add constraint fk_flight_departure_airport foreign key (departure_airport_id) "
                + "references t_airport(airport_id) on delete restrict on update cascade"
        );
        JdbcSchemaDdl.ensureForeignKey(
            jdbcTemplate,
            "t_flight",
            "fk_flight_arrive_airport",
            "alter table t_flight add constraint fk_flight_arrive_airport foreign key (arrive_airport_id) "
                + "references t_airport(airport_id) on delete restrict on update cascade"
        );
        jdbcTemplate.execute(
            "create table if not exists t_user_message ("
                + "message_id bigint primary key auto_increment,"
                + "user_id bigint not null,"
                + "title varchar(120) not null,"
                + "content text not null,"
                + "message_type varchar(32) not null default 'SYSTEM',"
                + "related_type varchar(32),"
                + "related_id bigint,"
                + "is_read tinyint not null default 0,"
                + "create_time datetime default current_timestamp,"
                + "key idx_user_msg_user(user_id),"
                + "key idx_user_msg_type(message_type)"
                + ")"
        );
    }
}
