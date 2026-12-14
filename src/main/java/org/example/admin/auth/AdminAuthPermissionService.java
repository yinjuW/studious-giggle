package org.example.admin.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 管理端鉴权与权限子域：管理员身份、角色、模块访问控制、权限矩阵、操作审计日志。
 * <p>
 * 从原 {@link org.example.admin.AdminService} 拆出，便于演进为独立部署的「认证/授权」服务或与网关策略对齐；仍与主应用共用数据源。
 */
@Service
public class AdminAuthPermissionService {

    private static final Set<String> ADMIN_MODULE_KEYS = Set.of(
        "dashboard",
        "flight_manage",
        "user_manage",
        "baggage_manage",
        "special_passenger_service_manage",
        "order_manage",
        "checkin_manage",
        "seat_hold_manage",
        "waitlist_manage",
        "payment_manage",
        "passenger_manage",
        "strategy_manage",
        "ad_manage",
        "admin_account_manage",
        "permission_manage",
        "action_log_manage",
        "city_manage",
        "city_image_manage",
        "airport_manage",
        "hotel_manage",
        "hotel_order_manage",
        "package_order_manage"
    );

    private final JdbcTemplate jdbcTemplate;

    public AdminAuthPermissionService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        ensureAccessControlTables();
        ensureDefaultPermissions();
    }

    public boolean isAdminAccount(String username) {
        if (username == null || username.isBlank()) {
            return false;
        }
        if ("admin".equalsIgnoreCase(username.trim())) {
            return true;
        }
        Long count = jdbcTemplate.queryForObject(
            "select count(*) from t_admin_user au join t_user u on u.user_id = au.user_id "
                + "where lower(u.username) = lower(?) and au.status = 1",
            Long.class,
            username.trim()
        );
        return count != null && count > 0;
    }

    public String getAdminRole(String username) {
        if (username == null || username.isBlank()) {
            return null;
        }
        if ("admin".equalsIgnoreCase(username.trim())) {
            return "SUPER_ADMIN";
        }
        List<String> roles = jdbcTemplate.query(
            "select role_code from t_admin_user au join t_user u on u.user_id = au.user_id "
                + "where lower(u.username) = lower(?) and au.status = 1 limit 1",
            (rs, i) -> rs.getString(1),
            username.trim()
        );
        return roles.isEmpty() ? null : roles.get(0);
    }

    public boolean canAccessAdminApi(String username, String method, String path) {
        String adminRole = getAdminRole(username);
        if (adminRole == null) {
            return false;
        }
        if ("SUPER_ADMIN".equalsIgnoreCase(adminRole)) {
            return true;
        }
        String moduleKey = resolveModuleKey(method, path);
        if (moduleKey == null) {
            return false;
        }
        Long allow = jdbcTemplate.queryForObject(
            "select count(*) from t_admin_permission where role_code=? and module_key=? and can_access=1",
            Long.class,
            adminRole,
            moduleKey
        );
        return allow != null && allow > 0;
    }

    public List<Map<String, Object>> listPermissionMatrix() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (String key : ADMIN_MODULE_KEYS) {
            Map<String, Object> row = new HashMap<>();
            row.put("moduleKey", key);
            row.put("moduleName", moduleNameByKey(key));
            row.put("superAdmin", true);
            row.put("operator", hasPermission("OPERATOR", key));
            row.put("viewer", hasPermission("VIEWER", key));
            rows.add(row);
        }
        return rows;
    }

    @Transactional
    public void savePermissionMatrix(List<Map<String, Object>> rows) {
        if (rows == null) {
            return;
        }
        for (Map<String, Object> row : rows) {
            String moduleKey = str(row.get("moduleKey"));
            if (!ADMIN_MODULE_KEYS.contains(moduleKey)) {
                continue;
            }
            upsertPermission("SUPER_ADMIN", moduleKey, true);
            upsertPermission("OPERATOR", moduleKey, parseBoolean(row.get("operator")));
            upsertPermission("VIEWER", moduleKey, parseBoolean(row.get("viewer")));
        }
    }

    public List<String> listCurrentAdminModuleKeys(String username) {
        String role = getAdminRole(username);
        if (role == null) {
            return List.of();
        }
        if ("SUPER_ADMIN".equalsIgnoreCase(role)) {
            return new ArrayList<>(ADMIN_MODULE_KEYS);
        }
        return jdbcTemplate.query(
            "select module_key from t_admin_permission where role_code=? and can_access=1",
            (rs, i) -> rs.getString(1),
            role
        );
    }

    public void logAdminAction(String username, String method, String path, String detail, String ipAddress) {
        if (username == null || username.isBlank() || path == null || !path.startsWith("/api/admin")) {
            return;
        }
        String moduleKey = resolveModuleKey(method, path);
        jdbcTemplate.update(
            "insert into t_admin_action_log(username, admin_role, module_key, request_method, request_path, detail, ip_address, create_time) "
                + "values (?,?,?,?,?,?,?,now())",
            username,
            getAdminRole(username),
            moduleKey == null ? "unknown" : moduleKey,
            method,
            path,
            detail == null ? "" : detail,
            ipAddress
        );
    }

    public List<Map<String, Object>> listAdminActionLogs(String username, String moduleKey, Integer limit) {
        StringBuilder sql = new StringBuilder(
            "select id, username, admin_role as adminRole, module_key as moduleKey, request_method as requestMethod, "
                + "request_path as requestPath, detail, ip_address as ipAddress, create_time as createTime "
                + "from t_admin_action_log where 1=1"
        );
        List<Object> args = new ArrayList<>();
        if (username != null && !username.isBlank()) {
            sql.append(" and username like ?");
            args.add("%" + username.trim() + "%");
        }
        if (moduleKey != null && !moduleKey.isBlank()) {
            sql.append(" and module_key = ?");
            args.add(moduleKey.trim());
        }
        sql.append(" order by id desc limit ?");
        args.add(limit == null || limit <= 0 ? 100 : Math.min(limit, 500));
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql.toString(), args.toArray());
        for (Map<String, Object> row : rows) {
            String mk = str(row.get("moduleKey"));
            row.put("moduleName", moduleNameByKey(mk));
            row.put(
                "actionSummaryZh",
                describeAdminActionZh(str(row.get("requestMethod")), str(row.get("requestPath")), mk)
            );
        }
        return rows;
    }

    /**
     * 根据 HTTP 方法与路径生成面向审计阅读的中文操作说明（与 {@link #moduleNameByKey} 互补）。
     */
    private static String describeAdminActionZh(String method, String path, String moduleKey) {
        String m = method == null ? "" : method.trim().toUpperCase(Locale.ROOT);
        String p = path == null ? "" : path.trim();
        if (p.isEmpty()) {
            return moduleNameByKey(moduleKey) + "（" + (m.isEmpty() ? "?" : m) + "）";
        }

        if (p.startsWith("/api/admin/permissions") && "PUT".equals(m)) {
            return "保存权限矩阵（角色-模块访问）";
        }

        if (p.startsWith("/api/admin/flights")) {
            if (p.contains("/dynamic-update")) {
                return "航班动态更新并通知关联乘客";
            }
            if (p.contains("/toggle-checkin")) {
                return "切换航班值机开放策略";
            }
            if ("POST".equals(m) && FLIGHTS_ROOT_POST.matcher(p).matches()) {
                return "新增航班";
            }
            if ("PUT".equals(m) && FLIGHTS_ID.matcher(p).matches()) {
                return "编辑航班信息";
            }
            if ("DELETE".equals(m) && FLIGHTS_ID.matcher(p).matches()) {
                return "删除航班";
            }
            return "航班管理（" + m + "）";
        }

        if (p.startsWith("/api/admin/users")) {
            if ("POST".equals(m) && USERS_ROOT_POST.matcher(p).matches()) {
                return "新增用户账号";
            }
            if ("PUT".equals(m) && USERS_ID.matcher(p).matches()) {
                return "修改用户信息";
            }
            if ("DELETE".equals(m) && USERS_ID.matcher(p).matches()) {
                return "删除用户";
            }
            if (p.contains("/reset-password")) {
                return "重置用户密码";
            }
            if (p.contains("/toggle-status")) {
                return "切换用户启用/禁用状态";
            }
            return "用户管理（" + m + "）";
        }

        if (p.startsWith("/api/admin/cities")) {
            if ("POST".equals(m) && CITIES_ROOT_POST.matcher(p).matches()) {
                return "新增城市";
            }
            if ("PUT".equals(m) && CITIES_ID.matcher(p).matches()) {
                return "编辑城市";
            }
            if ("DELETE".equals(m) && CITIES_ID.matcher(p).matches()) {
                return "删除城市";
            }
            return "城市管理（" + m + "）";
        }

        if (p.startsWith("/api/admin/city-images")) {
            if ("POST".equals(m) && CITY_IMAGES_ROOT_POST.matcher(p).matches()) {
                return "新增城市图片";
            }
            if ("PUT".equals(m) && CITY_IMAGES_ID.matcher(p).matches()) {
                return "编辑城市图片";
            }
            if ("DELETE".equals(m) && CITY_IMAGES_ID.matcher(p).matches()) {
                return "删除城市图片";
            }
            if (p.contains("/main")) {
                return "设置城市主图";
            }
            return "城市图片管理（" + m + "）";
        }

        if (p.startsWith("/api/admin/airports")) {
            if ("POST".equals(m) && AIRPORTS_ROOT_POST.matcher(p).matches()) {
                return "新增机场";
            }
            if ("PUT".equals(m) && AIRPORTS_ID.matcher(p).matches()) {
                return "编辑机场";
            }
            if ("DELETE".equals(m) && AIRPORTS_ID.matcher(p).matches()) {
                return "删除机场";
            }
            if (p.contains("/status")) {
                return "切换机场启用状态";
            }
            return "机场管理（" + m + "）";
        }

        if (p.startsWith("/api/admin/strategies")) {
            if ("POST".equals(m) && STRATEGIES_ROOT_POST.matcher(p).matches()) {
                return "新增出行攻略";
            }
            if ("PUT".equals(m) && STRATEGIES_ID.matcher(p).matches()) {
                return "编辑出行攻略";
            }
            if ("DELETE".equals(m) && STRATEGIES_ID.matcher(p).matches()) {
                return "删除出行攻略";
            }
            if (p.contains("/status")) {
                return "切换攻略上/下线状态";
            }
            return "攻略管理（" + m + "）";
        }

        if (p.startsWith("/api/admin/flight-orders") || p.startsWith("/api/admin/orders")) {
            if (p.contains("/status")) {
                return "更新机票订单状态";
            }
            if (p.contains("/cancel")) {
                return "取消机票订单";
            }
            if (p.contains("/refund")) {
                return "机票订单退票/退款";
            }
            return "机票订单管理（" + m + "）";
        }

        if (p.startsWith("/api/admin/hotels")) {
            if ("POST".equals(m) && HOTELS_ROOT_POST.matcher(p).matches()) {
                return "新增酒店";
            }
            if ("PUT".equals(m) && HOTELS_ID.matcher(p).matches()) {
                return "编辑酒店";
            }
            if ("DELETE".equals(m) && HOTELS_ID.matcher(p).matches()) {
                return "删除酒店";
            }
            if (p.contains("/status")) {
                return "切换酒店上架状态";
            }
            return "酒店管理（" + m + "）";
        }

        if (p.startsWith("/api/admin/hotel-orders")) {
            if (p.contains("/cancel")) {
                return "取消酒店订单";
            }
            if (p.contains("/refund")) {
                return "酒店订单退款";
            }
            return "酒店订单（" + m + "）";
        }

        if (p.startsWith("/api/admin/package-orders")) {
            if (p.contains("/cancel")) {
                return "取消套餐订单";
            }
            return "套餐订单（" + m + "）";
        }

        if (p.startsWith("/api/admin/payments")) {
            if (p.contains("/retry")) {
                return "支付记录重试/补单";
            }
            return "支付管理（" + m + "）";
        }

        if (p.startsWith("/api/admin/passengers")) {
            if ("PUT".equals(m) && PASSENGERS_ID.matcher(p).matches()) {
                return "编辑乘客资料";
            }
            if ("DELETE".equals(m) && PASSENGERS_ID.matcher(p).matches()) {
                return "删除乘客";
            }
            return "乘客管理（" + m + "）";
        }

        if (p.startsWith("/api/admin/baggage-services")) {
            if ("POST".equals(m) && BAGGAGE_ROOT_POST.matcher(p).matches()) {
                return "新增行李托运服务单";
            }
            if ("PUT".equals(m) && BAGGAGE_ID.matcher(p).matches()) {
                return "更新行李托运服务单";
            }
            if (p.contains("/refund")) {
                return "行李托运服务退款";
            }
            if ("DELETE".equals(m) && BAGGAGE_ID.matcher(p).matches()) {
                return "删除行李托运服务单";
            }
            return "行李托运管理（" + m + "）";
        }

        if (p.startsWith("/api/admin/special-passenger-services")) {
            if ("POST".equals(m) && SPS_ROOT_POST.matcher(p).matches()) {
                return "新增特殊旅客服务申请";
            }
            if ("PUT".equals(m) && SPS_ID.matcher(p).matches()) {
                return "更新特殊旅客服务申请";
            }
            if (p.contains("/audit")) {
                return "审核特殊旅客服务申请";
            }
            return "特殊旅客服务（" + m + "）";
        }

        if (p.startsWith("/api/admin/checkins")) {
            if (p.contains("/cancel")) {
                return "取消值机";
            }
            return "值机管理（" + m + "）";
        }

        if (p.startsWith("/api/admin/seat-holds")) {
            if (p.contains("/release")) {
                return "释放锁座";
            }
            return "锁座管理（" + m + "）";
        }

        if (p.startsWith("/api/admin/waitlists")) {
            if (p.contains("/cancel")) {
                return "取消航班候补";
            }
            return "候补管理（" + m + "）";
        }

        if (p.startsWith("/api/admin/admin-accounts")) {
            return "管理员账号（" + m + "）";
        }

        if (p.startsWith("/api/admin/dashboard")) {
            return "控制台数据（" + m + "）";
        }

        return moduleNameByKey(moduleKey) + "（" + (m.isEmpty() ? "写操作" : m) + "）";
    }

    private static final Pattern FLIGHTS_ROOT_POST = Pattern.compile("^/api/admin/flights/?$");
    private static final Pattern FLIGHTS_ID = Pattern.compile("^/api/admin/flights/\\d+$");
    private static final Pattern USERS_ROOT_POST = Pattern.compile("^/api/admin/users/?$");
    private static final Pattern USERS_ID = Pattern.compile("^/api/admin/users/\\d+$");
    private static final Pattern CITIES_ROOT_POST = Pattern.compile("^/api/admin/cities/?$");
    private static final Pattern CITIES_ID = Pattern.compile("^/api/admin/cities/\\d+$");
    private static final Pattern CITY_IMAGES_ROOT_POST = Pattern.compile("^/api/admin/city-images/?$");
    private static final Pattern CITY_IMAGES_ID = Pattern.compile("^/api/admin/city-images/\\d+$");
    private static final Pattern AIRPORTS_ROOT_POST = Pattern.compile("^/api/admin/airports/?$");
    private static final Pattern AIRPORTS_ID = Pattern.compile("^/api/admin/airports/\\d+$");
    private static final Pattern STRATEGIES_ROOT_POST = Pattern.compile("^/api/admin/strategies/?$");
    private static final Pattern STRATEGIES_ID = Pattern.compile("^/api/admin/strategies/\\d+$");
    private static final Pattern HOTELS_ROOT_POST = Pattern.compile("^/api/admin/hotels/?$");
    private static final Pattern HOTELS_ID = Pattern.compile("^/api/admin/hotels/\\d+$");
    private static final Pattern PASSENGERS_ID = Pattern.compile("^/api/admin/passengers/\\d+$");
    private static final Pattern BAGGAGE_ROOT_POST = Pattern.compile("^/api/admin/baggage-services/?$");
    private static final Pattern BAGGAGE_ID = Pattern.compile("^/api/admin/baggage-services/\\d+$");
    private static final Pattern SPS_ROOT_POST = Pattern.compile("^/api/admin/special-passenger-services/?$");
    private static final Pattern SPS_ID = Pattern.compile("^/api/admin/special-passenger-services/\\d+$");

    private void ensureAccessControlTables() {
        jdbcTemplate.execute(
            "create table if not exists t_admin_user ("
                + "id bigint primary key auto_increment,"
                + "user_id bigint not null unique,"
                + "role_code varchar(32) not null default 'OPERATOR',"
                + "status tinyint not null default 1,"
                + "create_time datetime default current_timestamp,"
                + "update_time datetime default current_timestamp on update current_timestamp"
                + ")"
        );
        jdbcTemplate.execute(
            "create table if not exists t_admin_permission ("
                + "id bigint primary key auto_increment,"
                + "role_code varchar(32) not null,"
                + "module_key varchar(64) not null,"
                + "can_access tinyint not null default 0,"
                + "create_time datetime default current_timestamp,"
                + "update_time datetime default current_timestamp on update current_timestamp,"
                + "unique key uk_role_module(role_code, module_key)"
                + ")"
        );
        jdbcTemplate.execute(
            "create table if not exists t_admin_action_log ("
                + "id bigint primary key auto_increment,"
                + "username varchar(64) not null,"
                + "admin_role varchar(32),"
                + "module_key varchar(64),"
                + "request_method varchar(16),"
                + "request_path varchar(255),"
                + "detail varchar(500),"
                + "ip_address varchar(64),"
                + "create_time datetime default current_timestamp"
                + ")"
        );
    }

    private void ensureDefaultPermissions() {
        for (String key : ADMIN_MODULE_KEYS) {
            upsertPermission("SUPER_ADMIN", key, true);
            boolean operatorDefault = !"permission_manage".equals(key) && !"admin_account_manage".equals(key);
            upsertPermission("OPERATOR", key, operatorDefault);
            boolean viewerDefault = "dashboard".equals(key)
                || "flight_manage".equals(key)
                || "order_manage".equals(key)
                || "user_manage".equals(key)
                || "strategy_manage".equals(key)
                || "ad_manage".equals(key)
                || "airport_manage".equals(key)
                || "action_log_manage".equals(key);
            upsertPermission("VIEWER", key, viewerDefault);
        }
    }

    private void upsertPermission(String roleCode, String moduleKey, boolean canAccess) {
        Long exists = jdbcTemplate.queryForObject(
            "select count(*) from t_admin_permission where role_code=? and module_key=?",
            Long.class,
            roleCode,
            moduleKey
        );
        if (exists != null && exists > 0) {
            jdbcTemplate.update(
                "update t_admin_permission set can_access=?, update_time=now() where role_code=? and module_key=?",
                canAccess ? 1 : 0,
                roleCode,
                moduleKey
            );
        } else {
            jdbcTemplate.update(
                "insert into t_admin_permission(role_code, module_key, can_access, create_time, update_time) values (?,?,?,now(),now())",
                roleCode,
                moduleKey,
                canAccess ? 1 : 0
            );
        }
    }

    private boolean hasPermission(String roleCode, String moduleKey) {
        Long allow = jdbcTemplate.queryForObject(
            "select count(*) from t_admin_permission where role_code=? and module_key=? and can_access=1",
            Long.class,
            roleCode,
            moduleKey
        );
        return allow != null && allow > 0;
    }

    private static boolean parseBoolean(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        if (value == null) {
            return false;
        }
        return Boolean.parseBoolean(String.valueOf(value));
    }

    private static String moduleNameByKey(String key) {
        return switch (key) {
            case "dashboard" -> "控制台";
            case "flight_manage" -> "航班管理";
            case "user_manage" -> "用户管理";
            case "baggage_manage" -> "行李托运管理";
            case "special_passenger_service_manage" -> "特殊旅客服务管理";
            case "order_manage" -> "订单管理";
            case "checkin_manage" -> "值机管理";
            case "seat_hold_manage" -> "锁座管理";
            case "waitlist_manage" -> "候补管理";
            case "payment_manage" -> "支付记录";
            case "passenger_manage" -> "乘客管理";
            case "strategy_manage" -> "出行攻略管理";
            case "ad_manage" -> "公告位管理";
            case "admin_account_manage" -> "管理员账号管理";
            case "permission_manage" -> "权限配置";
            case "action_log_manage" -> "管理员操作日志";
            case "city_manage" -> "城市管理";
            case "city_image_manage" -> "城市图片管理";
            case "airport_manage" -> "机场管理";
            case "hotel_manage" -> "酒店管理";
            case "hotel_order_manage" -> "酒店订单管理";
            case "package_order_manage" -> "套餐订单管理";
            case "unknown" -> "未识别模块";
            default -> key;
        };
    }

    private static String resolveModuleKey(String method, String path) {
        if (path == null) {
            return null;
        }
        if (path.startsWith("/api/admin/permissions")) {
            return "permission_manage";
        }
        if (path.startsWith("/api/admin/action-logs")) {
            return "action_log_manage";
        }
        if (path.startsWith("/api/admin/dashboard")) {
            return "dashboard";
        }
        if (path.startsWith("/api/admin/flights")) {
            return "flight_manage";
        }
        if (path.startsWith("/api/admin/users")) {
            return "user_manage";
        }
        if (path.startsWith("/api/admin/baggage-services")) {
            return "baggage_manage";
        }
        if (path.startsWith("/api/admin/special-passenger-services")) {
            return "special_passenger_service_manage";
        }
        if (path.startsWith("/api/admin/orders") || path.startsWith("/api/admin/flight-orders")) {
            return "order_manage";
        }
        if (path.startsWith("/api/admin/checkins")) {
            return "checkin_manage";
        }
        if (path.startsWith("/api/admin/seat-holds")) {
            return "seat_hold_manage";
        }
        if (path.startsWith("/api/admin/waitlists")) {
            return "waitlist_manage";
        }
        if (path.startsWith("/api/admin/payments")) {
            return "payment_manage";
        }
        if (path.startsWith("/api/admin/passengers")) {
            return "passenger_manage";
        }
        if (path.startsWith("/api/admin/strategies")) {
            return "strategy_manage";
        }
        if (path.startsWith("/api/admin/ads")) {
            return "ad_manage";
        }
        if (path.startsWith("/api/admin/admin-accounts")) {
            return "admin_account_manage";
        }
        if (path.startsWith("/api/admin/city-images")) {
            return "city_image_manage";
        }
        if (path.startsWith("/api/admin/cities")) {
            return "city_manage";
        }
        if (path.startsWith("/api/admin/airports")) {
            return "airport_manage";
        }
        if (path.startsWith("/api/admin/hotels")) {
            return "hotel_manage";
        }
        if (path.startsWith("/api/admin/hotel-orders")) {
            return "hotel_order_manage";
        }
        if (path.startsWith("/api/admin/package-orders")) {
            return "package_order_manage";
        }
        if (path.startsWith("/api/admin")) {
            return method != null ? "permission_manage" : null;
        }
        return null;
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }
}
