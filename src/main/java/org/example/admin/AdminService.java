package org.example.admin;

import org.example.admin.dashboard.AdminDashboardService;
import org.example.admin.dto.HotelUpsertRequest;
import org.example.admin.dto.StrategyUpsertRequest;
import org.example.admin.dto.UserCreateRequest;
import org.example.admin.dto.UserUpdateRequest;
import org.example.common.BusinessException;
import org.example.util.GenderUtil;
import org.example.util.PasswordUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * AdminService 现在主要负责 用户管理 + 攻略内容 + 控制台统计入口（委托）；订单/航班/权限等已在其他 *Service 中。
 * 管理端业务服务：仪表盘统计委托 {@link AdminDashboardService}；用户、酒店主数据写、攻略等运营 SQL 的封装。
 * 酒店/攻略写接口入参使用 {@link org.example.admin.dto} 下 record，与前端 JSON 契约对齐。
 * 城市/机场/航班及 {@code getFlightSeatOverview} 已整合至 {@link org.example.admin.masterdata.AdminMasterDataService}。
 * 机票/酒店/套餐订单、支付、乘客、行李、特殊旅客、值机、锁座、候补及酒店只读列表已整合至 {@link org.example.admin.commerce.AdminCommerceService}。
 * 管理员身份、角色、模块权限与操作审计已整合至 {@link org.example.admin.auth.AdminAuthPermissionService}；扩展表 DDL 自检整合至 {@link org.example.admin.bootstrap.AdminSchemaBootstrap}。
 * 统一通过 {@link org.springframework.jdbc.core.JdbcTemplate} 访问 MySQL；涉及多表写操作的方法使用 {@code @Transactional}。
 */
@Service
public class AdminService {
    private static final ObjectMapper STRATEGY_JSON = new ObjectMapper();

    private final JdbcTemplate jdbcTemplate;
    private final AdminDashboardService dashboardService;

    public AdminService(JdbcTemplate jdbcTemplate, AdminDashboardService dashboardService) {
        this.jdbcTemplate = jdbcTemplate;
        this.dashboardService = dashboardService;
    }

    // ==================== 仪表盘与统计（委托 {@link AdminDashboardService}）====================

    /**
     * 获取后台仪表盘统计数据（航班/用户/订单/支付/候补等）。
     *
     * @return 统计结果 Map，包含多个业务维度的数量与订单状态分布等字段。
     */
    public Map<String, Object> dashboardStats() {
        return dashboardService.dashboardStats();
    }

    /**
     * 获取仪表盘趋势图数据（近7天订单量/用户增长、航班销量TOP5）。
     */
    public Map<String, Object> dashboardTrends() {
        return dashboardService.dashboardTrends();
    }

    /**
     * 控制台报表导出数据（按时间范围）。
     */
    public Map<String, Object> dashboardReportData(String startDate, String endDate) {
        return dashboardService.dashboardReportData(startDate, endDate);
    }

    // ==================== 用户管理 ====================

    /**
     * 查询用户列表（可按用户名/手机号模糊筛选），全量；用于导出等场景。
     */
    public List<Map<String, Object>> listUsers(String username, String phone, String role, Boolean enabled, String createDateStart, String createDateEnd) {
        StringBuilder sql = new StringBuilder(userListSelectClause() + " from t_user where 1=1");
        List<Object> args = new ArrayList<>();
        appendUserListPredicates(sql, args, username, phone, role, enabled, createDateStart, createDateEnd);
        sql.append(" order by user_id desc");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    /**
     * 分页用户列表，与航班管理接口一致：{@code { list, total }}。
     */
    public Map<String, Object> listUsersPaged(
        String username,
        String phone,
        String role,
        Boolean enabled,
        String createDateStart,
        String createDateEnd,
        Integer page,
        Integer size
    ) {
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 200);

        StringBuilder fromWhere = new StringBuilder(" from t_user where 1=1");
        List<Object> args = new ArrayList<>();
        appendUserListPredicates(fromWhere, args, username, phone, role, enabled, createDateStart, createDateEnd);

        String countSql = "select count(*)" + fromWhere;
        Long total = jdbcTemplate.queryForObject(countSql, Long.class, args.toArray());
        if (total == null) {
            total = 0L;
        }

        // 使用字面量 limit/offset（p、s 已做边界校验），避免个别 JDBC 对「limit ? offset ?」绑定异常导致未分页、一次返回全表
        long offset = (long) (p - 1) * s;
        String dataSql = userListSelectClause() + fromWhere + " order by user_id desc limit " + s + " offset " + offset;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(dataSql, args.toArray());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", rows);
        out.put("total", total);
        return out;
    }

    private static String userListSelectClause() {
        return "select "
            + "user_id as id, username, phone, email, real_name as realName, gender, "
            + "case when status = 1 then true else false end as enabled, "
            + "case when lower(username) = 'admin' or exists(select 1 from t_admin_user au where au.user_id = t_user.user_id and au.status=1) "
            + "then 'ADMIN' else 'USER' end as role, "
            + "case when lower(t_user.username) = 'admin' then 'SUPER_ADMIN' else "
            + "(select au.role_code from t_admin_user au where au.user_id = t_user.user_id and au.status = 1 limit 1) end as adminRole, "
            + "create_time as createTime ";
    }

    private static void appendUserListPredicates(
        StringBuilder sql,
        List<Object> args,
        String username,
        String phone,
        String role,
        Boolean enabled,
        String createDateStart,
        String createDateEnd
    ) {
        if (username != null && !username.isBlank()) {
            sql.append(" and username like ?");
            args.add("%" + username.trim() + "%");
        }
        if (phone != null && !phone.isBlank()) {
            sql.append(" and phone like ?");
            args.add("%" + phone.trim() + "%");
        }
        if (enabled != null) {
            sql.append(" and status = ?");
            args.add(enabled ? 1 : 0);
        }
        if (role != null && !role.isBlank()) {
            if ("ADMIN".equalsIgnoreCase(role.trim())) {
                sql.append(" and (lower(username)='admin' or exists(select 1 from t_admin_user au where au.user_id=t_user.user_id and au.status=1))");
            } else if ("USER".equalsIgnoreCase(role.trim())) {
                sql.append(" and lower(username)<>'admin' and not exists(select 1 from t_admin_user au where au.user_id=t_user.user_id and au.status=1)");
            }
        }
        if (createDateStart != null && !createDateStart.isBlank()) {
            sql.append(" and date(create_time) >= ?");
            args.add(createDateStart.trim());
        }
        if (createDateEnd != null && !createDateEnd.isBlank()) {
            sql.append(" and date(create_time) <= ?");
            args.add(createDateEnd.trim());
        }
    }

    /**
     * 查询单个用户详情。
     *
     * @param userId 用户 ID
     * @return 用户详情 Map（包含 enabled/role 等展示字段）
     * @throws BusinessException 当用户不存在时抛出
     */
    public Map<String, Object> getUser(long userId) {
        try {
            return jdbcTemplate.queryForMap(
                "select user_id as id, username, phone, email, real_name as realName, "
                    + "gender, "
                    + "case when status = 1 then true else false end as enabled, "
                    + "case when lower(username) = 'admin' or exists(select 1 from t_admin_user au where au.user_id=t_user.user_id and au.status=1) "
                    + "then 'ADMIN' else 'USER' end as role, "
                    + "case when lower(t_user.username) = 'admin' then 'SUPER_ADMIN' else "
                    + "(select au.role_code from t_admin_user au where au.user_id = t_user.user_id and au.status = 1 limit 1) end as adminRole, "
                    + "create_time as createTime from t_user where user_id = ?",
                userId
            );
        } catch (Exception e) {
            throw new BusinessException("用户不存在");
        }
    }

    @Transactional
    /**
     * 启用/禁用用户账号：同步更新 {@code t_user.status} 与（若存在）{@code t_admin_user.status}。
     *
     * @param userId 用户 ID
     * @param enabled true 表示启用，false 表示禁用
     * @throws BusinessException 当用户不存在时抛出
     */
    public void toggleUserStatus(long userId, boolean enabled) {
        int n = jdbcTemplate.update(
            "update t_user set status=?, update_time=now() where user_id=?",
            enabled ? 1 : 0, userId
        );
        if (n == 0) {
            throw new BusinessException("用户不存在");
        }
        int st = enabled ? 1 : 0;
        jdbcTemplate.update(
            "update t_admin_user set status=?, update_time=now() where user_id=?",
            st, userId
        );
    }

    @Transactional
    /**
     * 重置用户密码为默认值（默认明文 {@code 123456}，以 MD5 形式入库）。
     *
     * @param userId 用户 ID
     * @throws BusinessException 当用户不存在时抛出
     */
    public void resetUserPassword(long userId) {
        String hash = PasswordUtil.hashForStore("123456");
        int n = jdbcTemplate.update(
            "update t_user set password_hash=?, update_time=now() where user_id=?",
            hash, userId
        );
        if (n == 0) {
            throw new BusinessException("用户不存在");
        }
    }

    @Transactional
    /**
     * 创建用户账号。
     *
     * @param body 请求体（包含 username/phone/password/enabled 等）
     * @throws BusinessException 当参数缺失、用户名/手机号重复或创建 admin 用户等非法行为时抛出
     */
    public void createUser(UserCreateRequest body) {
        String username = str(body.username());
        String phone = str(body.phone());
        String password = str(body.password());
        String realName = str(body.realName());
        String email = str(body.email());
        String idCard = str(body.idCard());
        int gender = GenderUtil.normalizeGender(body.gender(), idCard);
        String role = str(body.role());
        requireText(username, "用户名不能为空");
        requireText(phone, "手机号不能为空");
        requireText(password, "密码不能为空");
        if ("admin".equalsIgnoreCase(username)) {
            throw new BusinessException("请勿通过此接口创建 admin 账号");
        }
        Long u = jdbcTemplate.queryForObject("select count(*) from t_user where username=?", Long.class, username);
        if (u != null && u > 0) {
            throw new BusinessException("用户名已存在");
        }
        Long p = jdbcTemplate.queryForObject("select count(*) from t_user where phone=?", Long.class, phone);
        if (p != null && p > 0) {
            throw new BusinessException("手机号已被占用");
        }
        if (!email.isEmpty()) {
            Long e = jdbcTemplate.queryForObject("select count(*) from t_user where email=?", Long.class, email);
            if (e != null && e > 0) {
                throw new BusinessException("邮箱已被占用");
            }
        }
        int status = 1;
        Boolean en = body.enabled();
        if (en != null && !en) {
            status = 0;
        }
        String hash = PasswordUtil.hashForStore(password);
        jdbcTemplate.update(
            "insert into t_user(username, real_name, phone, email, id_card, gender, password_hash, status, create_time, update_time) "
                + "values (?,?,?,?,?,?,?,?,now(),now())",
            username, realName.isEmpty() ? null : realName, phone, email.isEmpty() ? null : email,
            idCard.isEmpty() ? null : idCard, gender, hash, status
        );
        if ("ADMIN".equalsIgnoreCase(role)) {
            Long newUserId = jdbcTemplate.queryForObject("select last_insert_id()", Long.class);
            if (newUserId != null) {
                String code = normalizeAssignableAdminRole(body.adminRole());
                int auStatus = status == 1 ? 1 : 0;
                jdbcTemplate.update(
                    "insert into t_admin_user(user_id, role_code, status, create_time, update_time) values (?,?,?,now(),now())",
                    newUserId,
                    code,
                    auStatus
                );
            }
        }
    }

    @Transactional
    /**
     * 更新用户信息（手机号与状态可变更）。
     *
     * @param userId 用户 ID
     * @param body 请求体（包含 phone/enabled 等；{@link UserUpdateRequest} 对 {@code gender} 键是否出现有单独标记）
     * @throws BusinessException 当用户不存在或手机号被其他账号占用时抛出
     */
    public void updateUser(long userId, UserUpdateRequest body) {
        getUser(userId);
        String phone = str(body.getPhone());
        String realName = str(body.getRealName());
        String email = str(body.getEmail());
        String idCard = str(body.getIdCard());
        boolean hasGenderInput = body.isGenderKeyPresent() || !idCard.isEmpty();
        int gender = hasGenderInput
            ? GenderUtil.normalizeGender(body.getGender(), idCard)
            : jdbcTemplate.queryForObject("select ifnull(gender,0) from t_user where user_id=?", Integer.class, userId);
        String role = str(body.getRole());
        int status = 1;
        Boolean en = body.getEnabled();
        if (en != null) {
            status = en ? 1 : 0;
        }
        if (!phone.isEmpty()) {
            Long p = jdbcTemplate.queryForObject(
                "select count(*) from t_user where phone=? and user_id<>?",
                Long.class, phone, userId
            );
            if (p != null && p > 0) {
                throw new BusinessException("手机号已被其他账号占用");
            }
            if (!email.isEmpty()) {
                Long e = jdbcTemplate.queryForObject(
                    "select count(*) from t_user where email=? and user_id<>?",
                    Long.class, email, userId
                );
                if (e != null && e > 0) {
                    throw new BusinessException("邮箱已被其他账号占用");
                }
            }
            jdbcTemplate.update(
                "update t_user set real_name=?, phone=?, email=?, gender=?, status=?, update_time=now() where user_id=?",
                realName.isEmpty() ? null : realName,
                phone,
                email.isEmpty() ? null : email,
                gender,
                status,
                userId
            );
        } else {
            jdbcTemplate.update(
                "update t_user set real_name=?, email=?, gender=?, status=?, update_time=now() where user_id=?",
                realName.isEmpty() ? null : realName,
                email.isEmpty() ? null : email,
                gender,
                status,
                userId
            );
        }
        if ("admin".equalsIgnoreCase(jdbcTemplate.queryForObject("select username from t_user where user_id=?", String.class, userId))) {
            return;
        }
        if ("ADMIN".equalsIgnoreCase(role)) {
            Long exists = jdbcTemplate.queryForObject("select count(*) from t_admin_user where user_id=?", Long.class, userId);
            String adminRoleIn = str(body.getAdminRole());
            if (exists != null && exists > 0) {
                if (!adminRoleIn.isEmpty()) {
                    String code = normalizeAssignableAdminRole(adminRoleIn);
                    jdbcTemplate.update(
                        "update t_admin_user set role_code=?, status=?, update_time=now() where user_id=?",
                        code, status, userId
                    );
                } else {
                    jdbcTemplate.update(
                        "update t_admin_user set status=?, update_time=now() where user_id=?",
                        status, userId
                    );
                }
            } else {
                jdbcTemplate.update(
                    "insert into t_admin_user(user_id, role_code, status, create_time, update_time) values (?,?,?,now(),now())",
                    userId,
                    normalizeAssignableAdminRole(adminRoleIn),
                    status
                );
            }
        } else if ("USER".equalsIgnoreCase(role)) {
            jdbcTemplate.update("delete from t_admin_user where user_id=?", userId);
        }
    }

    @Transactional
    /**
     * 删除用户账号（前置校验：禁止删除 admin；禁止删除存在关联数据的用户）。
     *
     * @param userId 用户 ID
     * @throws BusinessException 当用户不存在、或存在关联数据、或为 admin 时抛出
     */
    public void deleteUser(long userId) {
        String username;
        try {
            username = jdbcTemplate.queryForObject("select username from t_user where user_id=?", String.class, userId);
        } catch (Exception e) {
            throw new BusinessException("用户不存在");
        }
        if (username != null && "admin".equalsIgnoreCase(username)) {
            throw new BusinessException("不能删除管理员账户");
        }
        if (countUserRefs(userId) > 0) {
            throw new BusinessException("用户存在订单或乘客等关联数据，无法删除；可改用禁用");
        }
        jdbcTemplate.update("delete from t_admin_user where user_id=?", userId);
        jdbcTemplate.update("delete from t_user where user_id=?", userId);
    }

    /** 删除用户前统计订单、乘客、锁座、候补等关联数量 */
    private long countUserRefs(long userId) {
        Long a = jdbcTemplate.queryForObject("select count(*) from t_flight_order where user_id=?", Long.class, userId);
        Long d = jdbcTemplate.queryForObject("select count(*) from t_passenger where user_id=?", Long.class, userId);
        Long e = jdbcTemplate.queryForObject("select count(*) from t_seat_hold where user_id=?", Long.class, userId);
        Long f = jdbcTemplate.queryForObject("select count(*) from t_waitlist where user_id=?", Long.class, userId);
        long sum = 0;
        for (Long x : new Long[]{a, d, e, f}) {
            if (x != null) {
                sum += x;
            }
        }
        return sum;
    }


    @Transactional
    /**
     * 创建酒店信息（写入 {@code t_hotel}）。
     *
     * @param body 请求参数 Map（包含 hotelName/cityId/address/price/starLevel 等）
     * @return 新酒店 ID；插入失败时返回 0
     * @throws BusinessException 当必填参数缺失或参数校验失败时抛出
     */
    public long createHotel(HotelUpsertRequest body) {
        String name = str(body.hotelName());
        long cityId = parseLong(body.cityId(), "城市ID无效");
        String address = str(body.address());
        BigDecimal price = toDecimal(body.price());
        int star = body.starLevel() != null ? body.starLevel() : 3;
        requireText(name, "酒店名称不能为空");
        requireText(address, "地址不能为空");
        BigDecimal score = normalizeHotelScore(body.score());
        int commentCount = normalizeHotelCommentCount(body.commentCount());
        jdbcTemplate.update(
            "insert into t_hotel(hotel_name, city_id, address, price, star_level, score, comment_count, status, create_time, update_time) "
                + "values (?,?,?,?,?,?,?,1,now(),now())",
            name, cityId, address, price, star, score, commentCount
        );
        Long id = jdbcTemplate.queryForObject("select last_insert_id()", Long.class);
        return id == null ? 0L : id;
    }

    @Transactional
    /**
     * 更新酒店信息。
     *
     * @param hotelId 酒店 ID
     * @param body 请求参数（hotelName/cityId/address/price/starLevel）
     * @throws BusinessException 当酒店不存在或参数校验失败时抛出
     */
    public void updateHotel(long hotelId, HotelUpsertRequest body) {
        String name = str(body.hotelName());
        long cityId = parseLong(body.cityId(), "城市ID无效");
        String address = str(body.address());
        BigDecimal price = toDecimal(body.price());
        int star = body.starLevel() != null ? body.starLevel() : 3;
        requireText(name, "酒店名称不能为空");
        List<Map<String, Object>> curRows = jdbcTemplate.queryForList(
            "select score, comment_count from t_hotel where hotel_id=?",
            hotelId
        );
        if (curRows.isEmpty()) {
            throw new BusinessException("酒店不存在");
        }
        Map<String, Object> cur = curRows.get(0);
        BigDecimal score = body.score() == null
            ? toDecimal(cur.get("score"))
            : normalizeHotelScore(body.score());
        int commentCount = body.commentCount() == null
            ? ((Number) cur.get("comment_count")).intValue()
            : normalizeHotelCommentCount(body.commentCount());
        int n = jdbcTemplate.update(
            "update t_hotel set hotel_name=?, city_id=?, address=?, price=?, star_level=?, score=?, comment_count=?, update_time=now() where hotel_id=?",
            name, cityId, address, price, star, score, commentCount, hotelId
        );
        if (n == 0) {
            throw new BusinessException("酒店不存在");
        }
    }

    @Transactional
    /**
     * 删除/下架酒店（将 {@code t_hotel.status} 置为 0）。
     *
     * @param hotelId 酒店 ID
     * @throws BusinessException 当酒店不存在时抛出
     */
    public void deleteHotel(long hotelId) {
        int n = jdbcTemplate.update("update t_hotel set status=0, update_time=now() where hotel_id=?", hotelId);
        if (n == 0) {
            throw new BusinessException("酒店不存在");
        }
    }

    @Transactional
    /**
     * 设置酒店启用/停用状态。
     *
     * @param hotelId 酒店 ID
     * @param status 状态字符串（ENABLED/DISABLED）
     * @throws BusinessException 当酒店不存在时抛出
     */
    public void setHotelStatus(long hotelId, String status) {
        int st = "ENABLED".equalsIgnoreCase(status) ? 1 : 0;
        int n = jdbcTemplate.update("update t_hotel set status=?, update_time=now() where hotel_id=?", st, hotelId);
        if (n == 0) {
            throw new BusinessException("酒店不存在");
        }
    }

    // ==================== 攻略内容 ====================

    /**
     * 查询攻略列表（可按标题、城市、类型筛选）。
     *
     * @param title 标题（可选，模糊匹配）
     * @param cityId 城市 ID（可选）
     * @param type 攻略类型（可选）
     * @return 攻略列表，每行以 Map 形式返回（包含 collectCount/likeCount/status 等）
     */
    public List<Map<String, Object>> listStrategies(String title, Long cityId, String type) {
        StringBuilder sql = new StringBuilder(STRATEGY_LIST_SELECT + STRATEGY_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendStrategyListPredicates(sql, args, title, cityId, type);
        sql.append(" order by s.strategy_id desc");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    public Map<String, Object> listStrategiesPaged(String title, Long cityId, String type, Integer page, Integer size) {
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 200);
        StringBuilder fromWhere = new StringBuilder(STRATEGY_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendStrategyListPredicates(fromWhere, args, title, cityId, type);
        Long total = jdbcTemplate.queryForObject("select count(*)" + fromWhere, Long.class, args.toArray());
        if (total == null) {
            total = 0L;
        }
        long offset = (long) (p - 1) * s;
        String dataSql = STRATEGY_LIST_SELECT + fromWhere + " order by s.strategy_id desc limit " + s + " offset " + offset;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(dataSql, args.toArray());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", rows);
        out.put("total", total);
        return out;
    }

    private static final String STRATEGY_LIST_SELECT =
        "select s.strategy_id as id, s.city_id as cityId, c.city_name as cityName, s.title, s.type, "
            + "coalesce(s.cover_image_url,'') as coverImageUrl, "
            + "case when s.city_hotel_ids is null then '' else cast(s.city_hotel_ids as char charset utf8mb4) end as cityHotelIds, "
            + "s.view_count as viewCount, "
            + "(select count(*) from t_strategy_collect sc where sc.strategy_id = s.strategy_id) as collectCount, "
            + "(select count(*) from t_strategy_like sl where sl.strategy_id = s.strategy_id) as likeCount, "
            + "case when s.status = 1 then 'ONLINE' else 'OFFLINE' end as status, s.create_time as createTime ";

    private static final String STRATEGY_LIST_FROM = "from t_strategy s join t_city c on c.city_id = s.city_id where 1=1";

    private static void appendStrategyListPredicates(StringBuilder sql, List<Object> args, String title, Long cityId, String type) {
        if (title != null && !title.isBlank()) {
            sql.append(" and s.title like ?");
            args.add("%" + title.trim() + "%");
        }
        if (cityId != null) {
            sql.append(" and s.city_id = ?");
            args.add(cityId);
        }
        if (type != null && !type.isBlank()) {
            sql.append(" and s.type = ?");
            args.add(type.trim());
        }
    }

    /**
     * 查询单个攻略详情。
     *
     * @param strategyId 攻略 ID
     * @return 攻略详情 Map
     * @throws BusinessException 当攻略不存在时抛出
     */
    public Map<String, Object> getStrategy(long strategyId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select s.strategy_id as id, s.city_id as cityId, c.city_name as cityName, s.title, s.content, s.type, "
                + "coalesce(s.cover_image_url,'') as coverImageUrl, "
                + "case when s.city_hotel_ids is null then '' else cast(s.city_hotel_ids as char charset utf8mb4) end as cityHotelIds, "
                + "s.view_count as viewCount, case when s.status=1 then 'ONLINE' else 'OFFLINE' end as status, "
                + "s.create_time as createTime "
                + "from t_strategy s join t_city c on c.city_id=s.city_id where s.strategy_id=?",
            strategyId
        );
        if (rows.isEmpty()) {
            throw new BusinessException("攻略不存在");
        }
        return rows.get(0);
    }

    @Transactional
    /**
     * 创建攻略信息（写入 {@code t_strategy}）。
     *
     * @param body 请求参数 Map（包含 cityId/title/content/type 等）
     * @return 新攻略 ID；插入失败时返回 0
     * @throws BusinessException 当必填字段缺失或参数校验失败时抛出
     */
    public long createStrategy(StrategyUpsertRequest body) {
        long cityId = parseLong(body.cityId(), "城市ID无效");
        String title = str(body.title());
        String content = str(body.content());
        String type = str(body.type());
        String cover = str(body.coverImageUrl());
        requireText(title, "标题不能为空");
        requireText(content, "内容不能为空");
        String cityHotelsJson = normalizeStrategyCityHotelIdsJson(body.cityHotelIds());
        jdbcTemplate.update(
            "insert into t_strategy(city_id, title, content, cover_image_url, city_hotel_ids, type, view_count, status, create_time, update_time) "
                + "values (?,?,?,?,?,?,0,1,now(),now())",
            cityId, title, content, cover.isEmpty() ? null : cover, cityHotelsJson, type.isEmpty() ? "GUIDE" : type
        );
        Long id = jdbcTemplate.queryForObject("select last_insert_id()", Long.class);
        return id == null ? 0L : id;
    }

    @Transactional
    /**
     * 更新攻略信息。
     *
     * @param strategyId 攻略 ID
     * @param body 请求参数（cityId/title/content/type/coverImageUrl）
     * @throws BusinessException 当攻略不存在或参数校验失败时抛出
     */
    public void updateStrategy(long strategyId, StrategyUpsertRequest body) {
        long cityId = parseLong(body.cityId(), "城市ID无效");
        String title = str(body.title());
        String content = str(body.content());
        String type = str(body.type());
        String cover = str(body.coverImageUrl());
        requireText(title, "标题不能为空");
        requireText(content, "内容不能为空");
        List<Map<String, Object>> stratCur = jdbcTemplate.queryForList(
            "select case when city_hotel_ids is null then '' else cast(city_hotel_ids as char charset utf8mb4) end as h "
                + "from t_strategy where strategy_id=?",
            strategyId
        );
        if (stratCur.isEmpty()) {
            throw new BusinessException("攻略不存在");
        }
        String rawHotels = body.cityHotelIds();
        if (rawHotels == null) {
            Object h = stratCur.get(0).get("h");
            rawHotels = h == null ? "" : String.valueOf(h);
        }
        String cityHotelsJson = normalizeStrategyCityHotelIdsJson(rawHotels);
        int n = jdbcTemplate.update(
            "update t_strategy set city_id=?, title=?, content=?, cover_image_url=?, city_hotel_ids=?, type=?, update_time=now() where strategy_id=?",
            cityId, title, content, cover.isEmpty() ? null : cover, cityHotelsJson, type.isEmpty() ? "GUIDE" : type, strategyId
        );
        if (n == 0) {
            throw new BusinessException("攻略不存在");
        }
    }

    @Transactional
    /**
     * 删除/下线攻略（将 {@code t_strategy.status} 置为 0）。
     *
     * @param strategyId 攻略 ID
     * @throws BusinessException 当攻略不存在时抛出
     */
    public void deleteStrategy(long strategyId) {
        int n = jdbcTemplate.update("update t_strategy set status=0, update_time=now() where strategy_id=?", strategyId);
        if (n == 0) {
            throw new BusinessException("攻略不存在");
        }
    }

    @Transactional
    /**
     * 设置攻略上下线状态。
     *
     * @param strategyId 攻略 ID
     * @param status 状态字符串（ONLINE/OFFLINE）
     * @throws BusinessException 当攻略不存在时抛出
     */
    public void setStrategyStatus(long strategyId, String status) {
        int st = "ONLINE".equalsIgnoreCase(status) ? 1 : 0;
        int n = jdbcTemplate.update("update t_strategy set status=?, update_time=now() where strategy_id=?", st, strategyId);
        if (n == 0) {
            throw new BusinessException("攻略不存在");
        }
    }

    private static String normalizeStrategyCityHotelIdsJson(String raw) {
        String t = str(raw).trim();
        if (t.isEmpty()) {
            return null;
        }
        try {
            JsonNode n = STRATEGY_JSON.readTree(t);
            if (!n.isArray()) {
                throw new BusinessException("关联酒店ID须为 JSON 数组，例如 [1,2,3]");
            }
            return STRATEGY_JSON.writeValueAsString(n);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException("关联酒店ID JSON 无效");
        }
    }

    private static BigDecimal normalizeHotelScore(BigDecimal raw) {
        if (raw == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (raw.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("评分不能为负数");
        }
        BigDecimal cap = new BigDecimal("9.99");
        return raw.min(cap).setScale(2, RoundingMode.HALF_UP);
    }

    private static int normalizeHotelCommentCount(Integer raw) {
        if (raw == null) {
            return 0;
        }
        return Math.max(0, raw);
    }

    /** 接口可分配的后台角色（不含 {@code SUPER_ADMIN}，该角色由内置账号 {@code admin} 体现）。 */
    private static String normalizeAssignableAdminRole(String raw) {
        String c = str(raw).toUpperCase();
        if ("VIEWER".equals(c)) {
            return "VIEWER";
        }
        return "OPERATOR";
    }

    private static void requireText(String s, String msg) {
        if (s == null || s.isBlank()) {
            throw new BusinessException(msg);
        }
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private static BigDecimal toDecimal(Object o) {
        if (o == null) {
            return BigDecimal.ZERO;
        }
        if (o instanceof BigDecimal bd) {
            return bd;
        }
        if (o instanceof Number n) {
            return BigDecimal.valueOf(n.doubleValue());
        }
        try {
            return new BigDecimal(String.valueOf(o));
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    private static long parseLong(Object o, String err) {
        if (o == null) {
            throw new BusinessException(err);
        }
        try {
            return Long.parseLong(String.valueOf(o));
        } catch (NumberFormatException e) {
            throw new BusinessException(err);
        }
    }

    private static int parseInt(Object o, int def) {
        if (o == null) {
            return def;
        }
        try {
            return Integer.parseInt(String.valueOf(o));
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
