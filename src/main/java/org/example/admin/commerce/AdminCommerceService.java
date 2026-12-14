package org.example.admin.commerce;

import org.example.admin.commerce.dto.BaggageServiceCreateRequest;
import org.example.admin.commerce.dto.BaggageServiceUpdateRequest;
import org.example.admin.commerce.dto.PassengerUpdateRequest;
import org.example.admin.commerce.dto.SpecialPassengerAuditRequest;
import org.example.admin.commerce.dto.SpecialPassengerServiceCreateRequest;
import org.example.admin.commerce.dto.SpecialPassengerServiceUpdateRequest;
import org.example.common.BusinessException;
import org.example.util.GenderUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 管理端交易与出行链路：机票/酒店/套餐订单、支付、乘客、行李、特殊旅客、值机、锁座、候补及酒店只读查询。
 * <p>
 * 从 {@link org.example.admin.AdminService} 拆出，聚焦订单、支付、值机、候补等交易与出行链路，与城市/机场/航班主数据（{@link org.example.admin.masterdata.AdminMasterDataService}）、攻略内容等解耦，便于单独演进与部署。
 */
@Service
public class AdminCommerceService {
    private final JdbcTemplate jdbcTemplate;

    public AdminCommerceService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 机票订单列表查询字段。
     * status：直接来自 {@code o.order_status}（如 PAID、CHECKED_IN）；与值机表同步依赖预订服务在值机/取消值机时维护订单状态。
     * seatNo：优先取 {@code t_checkin} 中仍为有效值机（{@code checkin_status = CHECKED}）的最近座位，否则回落到 {@code t_seat_hold}。
     * passengerName：根据 {@code o.passenger_ids}（JSON 数组）关联 {@code t_passenger} 聚合成展示名。
     * 注意：{@code passenger_ids} 为 JSON 类型时勿对列使用 {@code TRIM()}，否则在部分 MySQL 版本下条件异常导致子查询恒为空。
     */
    private static final String FLIGHT_ORDER_LIST_SELECT =
        "select "
            + "o.order_id as id, o.order_no as orderNo, o.user_id as userId, u.username as username, "
            + "o.flight_id as flightId, f.flight_no as flightNo, "
            + "coalesce((select c.seat_no from t_checkin c where c.order_id = o.order_id and c.checkin_status = 'CHECKED' order by c.update_time desc limit 1), "
            + "         (select h.seat_no from t_seat_hold h where h.order_id = o.order_id order by h.update_time desc limit 1)) as seatNo, "
            + "(select group_concat(p.passenger_name order by p.passenger_id separator '、') "
            + " from t_passenger p "
            + " where p.user_id = o.user_id "
            + "   and json_length(coalesce(o.passenger_ids, json_array())) > 0 "
            + "   and json_contains(o.passenger_ids, cast(p.passenger_id as json), '$')) as passengerName, "
            + "o.total_amount as price, o.total_amount as totalPrice, o.order_status as status, "
            + "(select p.pay_no from t_payment p where p.order_id = o.order_id order by p.create_time desc limit 1) as paymentNo, "
            + "o.create_time as createTime, o.pay_time as payTime, f.depart_time as flightDepartTime, f.arrive_time as arriveTime ";

    private static final String FLIGHT_ORDER_LIST_FROM =
        "from t_flight_order o "
            + "join t_user u on u.user_id = o.user_id "
            + "join t_flight f on f.flight_id = o.flight_id "
            + "where 1=1";

    // ==================== 机票订单 ====================

    /**
     * 查询机票订单列表。
     * <p>
     * 「状态」列为 {@code t_flight_order.order_status}；已值机展示为 CHECKED_IN 时表示订单层已标记值机完成，
     * 取消值机后应由预订服务在无人仍为 CHECKED 时把订单改回 PAID，列表刷新即可与前台一致。
     *
     * @param userId 用户 ID（可选，精确匹配）
     * @param flightId 航班 ID（可选，精确匹配）
     * @param status 订单状态（可选，精确匹配，如 CREATED/PAID 等）
     * @return 机票订单列表，每行以 Map 形式返回（包含 seatNo/paymentNo 等聚合字段）
     */
    public List<Map<String, Object>> listFlightOrders(Long userId, Long flightId, String status, String createDateStart, String createDateEnd) {
        StringBuilder sql = new StringBuilder(FLIGHT_ORDER_LIST_SELECT + FLIGHT_ORDER_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendFlightOrderListPredicates(sql, args, userId, flightId, status, createDateStart, createDateEnd);
        sql.append(" order by o.create_time desc");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    /**
     * 分页机票订单列表（与 {@link org.example.admin.AdminService#listUsersPaged} 一致：{@code { list, total }}）。
     * 使用字面量 limit/offset，避免部分 JDBC 对占位符分页绑定异常。
     */
    public Map<String, Object> listFlightOrdersPaged(
        Long userId,
        Long flightId,
        String status,
        String createDateStart,
        String createDateEnd,
        Integer page,
        Integer size
    ) {
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 200);
        StringBuilder fromWhere = new StringBuilder(FLIGHT_ORDER_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendFlightOrderListPredicates(fromWhere, args, userId, flightId, status, createDateStart, createDateEnd);
        Long total = jdbcTemplate.queryForObject("select count(*)" + fromWhere, Long.class, args.toArray());
        if (total == null) {
            total = 0L;
        }
        long offset = (long) (p - 1) * s;
        String dataSql = FLIGHT_ORDER_LIST_SELECT + fromWhere + " order by o.create_time desc limit " + s + " offset " + offset;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(dataSql, args.toArray());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", rows);
        out.put("total", total);
        return out;
    }

    private static void appendFlightOrderListPredicates(
        StringBuilder sql,
        List<Object> args,
        Long userId,
        Long flightId,
        String status,
        String createDateStart,
        String createDateEnd
    ) {
        if (userId != null) {
            sql.append(" and o.user_id = ?");
            args.add(userId);
        }
        if (flightId != null) {
            sql.append(" and o.flight_id = ?");
            args.add(flightId);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" and o.order_status = ?");
            args.add(status.trim());
        }
        if (createDateStart != null && !createDateStart.isBlank()) {
            sql.append(" and date(o.create_time) >= ?");
            args.add(createDateStart.trim());
        }
        if (createDateEnd != null && !createDateEnd.isBlank()) {
            sql.append(" and date(o.create_time) <= ?");
            args.add(createDateEnd.trim());
        }
    }

    /**
     * 查询单个机票订单详情。
     *
     * @param orderId 机票订单 ID
     * @return 机票订单详情 Map（包含 cabinType/passengerIds/payTime/ticketNo/refundTime 等）
     * @throws BusinessException 当订单不存在时抛出
     */
    public Map<String, Object> getFlightOrder(long orderId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select o.order_id as id, o.order_no as orderNo, o.user_id as userId, u.username as username, "
                + "o.flight_id as flightId, f.flight_no as flightNo, f.depart_time as flightDepartTime, f.arrive_time as arriveTime, "
                + "o.cabin_type as cabinType, o.passenger_ids as passengerIds, "
                + "o.total_amount as totalAmount, o.order_status as status, o.pay_time as payTime, "
                + "o.ticket_no as ticketNo, o.refund_time as refundTime, o.create_time as createTime "
                + "from t_flight_order o "
                + "join t_user u on u.user_id = o.user_id "
                + "join t_flight f on f.flight_id = o.flight_id where o.order_id = ?",
            orderId
        );
        if (rows.isEmpty()) {
            throw new BusinessException("订单不存在");
        }
        return rows.get(0);
    }

    /**
     * 查询机票订单全链路详情（订单/航班/乘客/支付/值机/行李/锁座）。
     */
    public Map<String, Object> getFlightOrderFullDetail(long orderId) {
        Map<String, Object> order = getFlightOrder(orderId);
        Long flightId = toLong(order.get("flightId"));
        Long userId = toLong(order.get("userId"));

        Map<String, Object> flight = jdbcTemplate.queryForMap(
            "select f.flight_id as id, f.flight_no as flightNo, f.depart_time as departureTime, f.arrive_time as arrivalTime, "
                + "c1.city_name as departureCity, c2.city_name as arrivalCity, "
                + "coalesce(f.total_seats, 180) as totalSeats, "
                + "(select count(*) from t_flight_order o where o.flight_id=f.flight_id and o.order_status in ('PAID','COMPLETED','CHECKED_IN')) as soldSeats "
                + "from t_flight f "
                + "join t_city c1 on c1.city_id=f.departure_city_id "
                + "join t_city c2 on c2.city_id=f.arrive_city_id "
                + "where f.flight_id=?",
            flightId
        );

        List<Long> passengerIds = parseLongIds(order.get("passengerIds"));
        List<Map<String, Object>> passengers = new ArrayList<>();
        if (!passengerIds.isEmpty()) {
            StringBuilder inSql = new StringBuilder();
            for (int i = 0; i < passengerIds.size(); i++) {
                if (i > 0) inSql.append(",");
                inSql.append("?");
            }
            passengers = jdbcTemplate.queryForList(
                "select passenger_id as id, passenger_name as passengerName, cert_type as certType, cert_no as certNo, phone "
                    + "from t_passenger where passenger_id in (" + inSql + ")",
                passengerIds.toArray()
            );
        }

        List<Map<String, Object>> payments = jdbcTemplate.queryForList(
            "select pay_id as id, pay_no as payNo, pay_type as payType, pay_status as payStatus, pay_amount as payAmount, pay_time as payTime, create_time as createTime "
                + "from t_payment where order_type='FLIGHT' and order_id=? order by create_time desc",
            orderId
        );
        List<Map<String, Object>> checkins = listCheckins(orderId, null, null, null);
        List<Map<String, Object>> baggageServices = listBaggageServices(userId, orderId, null, null);
        List<Map<String, Object>> seatHolds = jdbcTemplate.queryForList(
            "select hold_id as holdId, seat_no as seatNo, status, expire_time as expireTime, create_time as createTime "
                + "from t_seat_hold where order_id=? order by create_time desc",
            orderId
        );

        Map<String, Object> result = new HashMap<>();
        result.put("order", order);
        result.put("flight", flight);
        result.put("passengers", passengers);
        result.put("payments", payments);
        result.put("checkins", checkins);
        result.put("baggageServices", baggageServices);
        result.put("seatHolds", seatHolds);
        return result;
    }

    @Transactional
    /**
     * 取消机票订单（仅允许订单处于 CREATED 状态）。
     *
     * @param orderId 机票订单 ID
     * @throws BusinessException 当状态不允许取消或订单不存在时抛出
     */
    public void cancelFlightOrder(long orderId) {
        Map<String, Object> row = getFlightOrder(orderId);
        String st = String.valueOf(row.get("status"));
        if (!"CREATED".equals(st)) {
            throw new BusinessException("仅待支付订单可取消");
        }
        jdbcTemplate.update(
            "update t_flight_order set order_status='CANCELLED', update_time=now() where order_id=? and order_status='CREATED'",
            orderId
        );
        jdbcTemplate.update(
            "update t_seat_hold set status='RELEASED', order_id=null, update_time=now() where order_id=? and status in ('HELD','CONFIRMED')",
            orderId
        );
    }

    @Transactional
    /**
     * 退款机票订单：允许 {@code PAID} 或 {@code CHECKED_IN}；已值机时先作废值机记录再退款，与支付记录同步规则同原逻辑。
     *
     * @param orderId 机票订单 ID
     * @throws BusinessException 当状态不允许退款或订单不存在时抛出
     */
    public void refundFlightOrder(long orderId) {
        Map<String, Object> row = getFlightOrder(orderId);
        String st = String.valueOf(row.get("status"));
        if (!"PAID".equals(st) && !"CHECKED_IN".equals(st)) {
            throw new BusinessException("仅已支付或已值机订单可退款");
        }
        if ("CHECKED_IN".equals(st)) {
            jdbcTemplate.update(
                "update t_checkin set checkin_status='CANCELLED', update_time=now() where order_id=? and checkin_status='CHECKED'",
                orderId
            );
        }
        jdbcTemplate.update(
            "update t_flight_order set order_status='REFUNDED', refund_time=now(), update_time=now() where order_id=? and order_status in ('PAID','CHECKED_IN')",
            orderId
        );
        jdbcTemplate.update(
            "update t_payment set pay_status='FAIL', update_time=now() where order_type='FLIGHT' and order_id=? and pay_status='SUCCESS'",
            orderId
        );
    }

    /**
     * 管理端统一「改状态」入口（与前端 PUT /api/admin/orders/.../status 对齐）。
     * 仅允许安全子集：CANCELLED（CREATED 走取消逻辑；PENDING 关闭待支付并释放锁座）、REFUNDED（等同手动退款）。
     */
    @Transactional
    public void adminSetFlightOrderStatus(long orderId, String targetStatus) {
        if (targetStatus == null || targetStatus.isBlank()) {
            throw new BusinessException("缺少目标状态 status");
        }
        String target = targetStatus.trim().toUpperCase();
        Map<String, Object> row = getFlightOrder(orderId);
        String cur = String.valueOf(row.get("status"));
        if ("CANCELLED".equals(target)) {
            if ("CREATED".equals(cur)) {
                cancelFlightOrder(orderId);
                return;
            }
            if ("PENDING".equals(cur)) {
                int n = jdbcTemplate.update(
                    "update t_flight_order set order_status='CANCELLED', update_time=now() where order_id=? and order_status='PENDING'",
                    orderId
                );
                if (n == 0) {
                    throw new BusinessException("订单状态已变更，请刷新后重试");
                }
                jdbcTemplate.update(
                    "update t_seat_hold set status='RELEASED', order_id=null, update_time=now() where order_id=? and status in ('HELD','CONFIRMED')",
                    orderId
                );
                return;
            }
            throw new BusinessException("仅 CREATED 或 PENDING 状态可改为已取消");
        }
        if ("REFUNDED".equals(target)) {
            refundFlightOrder(orderId);
            return;
        }
        throw new BusinessException("管理端仅支持将机票订单设为 CANCELLED 或 REFUNDED");
    }

    // ==================== 酒店订单 ====================

    /**
     * 查询酒店订单列表。
     *
     * @param userId 用户 ID（可选）
     * @param hotelId 酒店 ID（可选）
     * @param status 订单状态（可选）
     * @return 酒店订单列表，每行以 Map 形式返回（包含 checkInDate/checkOutDate 等）
     */
    public List<Map<String, Object>> listHotelOrders(Long userId, Long hotelId, String status) {
        StringBuilder sql = new StringBuilder(
            "select o.hotel_order_id as id, o.hotel_order_no as orderNo, o.user_id as userId, "
                + "u.username as username, o.hotel_id as hotelId, h.hotel_name as hotelName, "
                + "o.check_in_date as checkInDate, o.check_out_date as checkOutDate, o.total_amount as totalAmount, "
                + "o.order_status as status, o.create_time as createTime "
                + "from t_hotel_order o "
                + "join t_user u on u.user_id = o.user_id "
                + "join t_hotel h on h.hotel_id = o.hotel_id where 1=1"
        );
        List<Object> args = new ArrayList<>();
        if (userId != null) {
            sql.append(" and o.user_id = ?");
            args.add(userId);
        }
        if (hotelId != null) {
            sql.append(" and o.hotel_id = ?");
            args.add(hotelId);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" and o.order_status = ?");
            args.add(status.trim());
        }
        sql.append(" order by o.create_time desc");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    /**
     * 查询单个酒店订单详情。
     *
     * @param hotelOrderId 酒店订单 ID
     * @return 酒店订单详情 Map
     * @throws BusinessException 当酒店订单不存在时抛出
     */
    public Map<String, Object> getHotelOrder(long hotelOrderId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select o.hotel_order_id as id, o.hotel_order_no as orderNo, o.user_id as userId, u.username as username, "
                + "o.hotel_id as hotelId, h.hotel_name as hotelName, o.check_in_date as checkInDate, o.check_out_date as checkOutDate, "
                + "o.room_count as roomCount, o.total_amount as totalAmount, o.order_status as status, o.create_time as createTime "
                + "from t_hotel_order o join t_user u on u.user_id=o.user_id join t_hotel h on h.hotel_id=o.hotel_id "
                + "where o.hotel_order_id=?",
            hotelOrderId
        );
        if (rows.isEmpty()) {
            throw new BusinessException("酒店订单不存在");
        }
        return rows.get(0);
    }

    @Transactional
    /**
     * 取消酒店订单（允许 CREATED/PENDING 状态）。
     *
     * @param hotelOrderId 酒店订单 ID
     * @throws BusinessException 当状态不允许取消或订单不存在时抛出
     */
    public void cancelHotelOrder(long hotelOrderId) {
        Map<String, Object> row = getHotelOrder(hotelOrderId);
        String st = String.valueOf(row.get("status"));
        if (!"CREATED".equals(st) && !"PENDING".equals(st)) {
            throw new BusinessException("当前状态不可取消");
        }
        jdbcTemplate.update(
            "update t_hotel_order set order_status='CANCELLED', update_time=now() where hotel_order_id=?",
            hotelOrderId
        );
    }

    @Transactional
    /**
     * 退款酒店订单（允许 PAID/CONFIRMED 状态；并同步支付记录）。
     *
     * @param hotelOrderId 酒店订单 ID
     * @throws BusinessException 当状态不允许退款或订单不存在时抛出
     */
    public void refundHotelOrder(long hotelOrderId) {
        Map<String, Object> row = getHotelOrder(hotelOrderId);
        String st = String.valueOf(row.get("status"));
        if (!"PAID".equals(st) && !"CONFIRMED".equals(st)) {
            throw new BusinessException("当前状态不可退款");
        }
        jdbcTemplate.update(
            "update t_hotel_order set order_status='REFUNDED', update_time=now() where hotel_order_id=?",
            hotelOrderId
        );
        jdbcTemplate.update(
            "update t_payment set pay_status='FAIL', update_time=now() where order_type='HOTEL' and order_id=? and pay_status='SUCCESS'",
            hotelOrderId
        );
    }

    // ==================== 套餐订单 ====================

    /**
     * 查询套餐订单列表。
     *
     * @param userId 用户 ID（可选）
     * @param status 套餐状态（可选）
     * @return 套餐订单列表，每行以 Map 形式返回（包含 flightOrderNo/hotelOrderNo 等）
     */
    public List<Map<String, Object>> listPackageOrders(Long userId, String status) {
        StringBuilder sql = new StringBuilder(
            "select p.package_id as id, p.package_no as packageNo, p.user_id as userId, u.username as username, "
                + "p.flight_order_id as flightOrderId, p.hotel_order_id as hotelOrderId, "
                + "f.order_no as flightOrderNo, h.hotel_order_no as hotelOrderNo, "
                + "p.package_price as totalAmount, p.package_status as status, p.create_time as createTime "
                + "from t_package_order p "
                + "join t_user u on u.user_id = p.user_id "
                + "left join t_flight_order f on f.order_id = p.flight_order_id "
                + "left join t_hotel_order h on h.hotel_order_id = p.hotel_order_id where 1=1"
        );
        List<Object> args = new ArrayList<>();
        if (userId != null) {
            sql.append(" and p.user_id = ?");
            args.add(userId);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" and p.package_status = ?");
            args.add(status.trim());
        }
        sql.append(" order by p.create_time desc");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    /**
     * 查询单个套餐订单详情。
     *
     * @param packageId 套餐订单 ID
     * @return 套餐订单详情 Map
     * @throws BusinessException 当套餐订单不存在时抛出
     */
    public Map<String, Object> getPackageOrder(long packageId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select p.package_id as id, p.package_no as packageNo, p.user_id as userId, u.username as username, "
                + "p.flight_order_id as flightOrderId, p.hotel_order_id as hotelOrderId, "
                + "p.package_price as totalAmount, p.package_status as status, p.create_time as createTime "
                + "from t_package_order p join t_user u on u.user_id=p.user_id where p.package_id=?",
            packageId
        );
        if (rows.isEmpty()) {
            throw new BusinessException("套餐订单不存在");
        }
        return rows.get(0);
    }

    @Transactional
    /**
     * 取消套餐订单（并同步关联机票/酒店订单状态为取消）。
     *
     * @param packageId 套餐订单 ID
     * @throws BusinessException 当状态不允许取消或订单不存在时抛出
     */
    public void cancelPackageOrder(long packageId) {
        Map<String, Object> pkg = getPackageOrder(packageId);
        String st = String.valueOf(pkg.get("status"));
        if ("CANCELLED".equals(st) || "REFUNDED".equals(st)) {
            throw new BusinessException("订单已关闭");
        }
        Number fo = (Number) pkg.get("flightOrderId");
        Number ho = (Number) pkg.get("hotelOrderId");
        jdbcTemplate.update(
            "update t_package_order set package_status='CANCELLED', update_time=now() where package_id=?",
            packageId
        );
        if (fo != null) {
            jdbcTemplate.update(
                "update t_flight_order set order_status='CANCELLED', update_time=now() where order_id=? and order_status='CREATED'",
                fo.longValue()
            );
        }
        if (ho != null) {
            jdbcTemplate.update(
                "update t_hotel_order set order_status='CANCELLED', update_time=now() where hotel_order_id=?",
                ho.longValue()
            );
        }
    }

    // ==================== 支付记录 ====================

    /**
     * 查询支付记录列表。
     *
     * @param payNo 支付单号（可选，模糊匹配）
     * @param orderType 订单类型（可选，如 FLIGHT/HOTEL/PACKAGE）
     * @param payStatus 支付状态（可选）
     * @return 支付记录列表，每行以 Map 形式返回（含 payTime/callbackPayload 等）
     */
    public List<Map<String, Object>> listPayments(String payNo, String orderType, String payStatus, String recordDateStart, String recordDateEnd) {
        StringBuilder sql = new StringBuilder(PAYMENT_LIST_SELECT + PAYMENT_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendPaymentListPredicates(sql, args, payNo, orderType, payStatus, recordDateStart, recordDateEnd);
        sql.append(" order by create_time desc");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    public Map<String, Object> listPaymentsPaged(
        String payNo,
        String orderType,
        String payStatus,
        String recordDateStart,
        String recordDateEnd,
        Integer page,
        Integer size
    ) {
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 200);
        StringBuilder fromWhere = new StringBuilder(PAYMENT_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendPaymentListPredicates(fromWhere, args, payNo, orderType, payStatus, recordDateStart, recordDateEnd);
        Long total = jdbcTemplate.queryForObject("select count(*)" + fromWhere, Long.class, args.toArray());
        if (total == null) {
            total = 0L;
        }
        long offset = (long) (p - 1) * s;
        String dataSql = PAYMENT_LIST_SELECT + fromWhere + " order by create_time desc limit " + s + " offset " + offset;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(dataSql, args.toArray());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", rows);
        out.put("total", total);
        return out;
    }

    private static final String PAYMENT_LIST_SELECT =
        "select pay_id as id, pay_no as payNo, order_type as orderType, order_id as orderId, "
            + "pay_amount as payAmount, pay_type as payType, pay_status as payStatus, pay_time as payTime, "
            + "callback_payload as callbackPayload, create_time as createTime ";

    private static final String PAYMENT_LIST_FROM = "from t_payment where 1=1";

    private static void appendPaymentListPredicates(
        StringBuilder sql,
        List<Object> args,
        String payNo,
        String orderType,
        String payStatus,
        String recordDateStart,
        String recordDateEnd
    ) {
        if (payNo != null && !payNo.isBlank()) {
            sql.append(" and pay_no like ?");
            args.add("%" + payNo.trim() + "%");
        }
        if (orderType != null && !orderType.isBlank()) {
            sql.append(" and order_type = ?");
            args.add(orderType.trim());
        }
        if (payStatus != null && !payStatus.isBlank()) {
            sql.append(" and pay_status = ?");
            args.add(payStatus.trim());
        }
        if (recordDateStart != null && !recordDateStart.isBlank()) {
            sql.append(" and date(coalesce(pay_time, update_time, create_time)) >= ?");
            args.add(recordDateStart.trim());
        }
        if (recordDateEnd != null && !recordDateEnd.isBlank()) {
            sql.append(" and date(coalesce(pay_time, update_time, create_time)) <= ?");
            args.add(recordDateEnd.trim());
        }
    }

    /**
     * 查询单个支付记录详情。
     *
     * @param payId 支付记录 ID
     * @return 支付记录详情 Map
     * @throws BusinessException 当支付记录不存在时抛出
     */
    public Map<String, Object> getPayment(long payId) {
        try {
            return jdbcTemplate.queryForMap(
                "select pay_id as id, pay_no as payNo, order_type as orderType, order_id as orderId, "
                    + "pay_amount as payAmount, pay_type as payType, pay_status as payStatus, pay_time as payTime, "
                    + "callback_payload as callbackPayload, create_time as createTime, update_time as updateTime "
                    + "from t_payment where pay_id = ?",
                payId
            );
        } catch (Exception e) {
            throw new BusinessException("支付记录不存在");
        }
    }

    @Transactional
    /**
     * 标记失败支付记录为待支付（PENDING），以支持后续重试流程。
     *
     * @param payId 支付记录 ID
     * @throws BusinessException 当支付状态不是 FAIL 时抛出
     */
    public void retryPayment(long payId) {
        Map<String, Object> p = getPayment(payId);
        String st = String.valueOf(p.get("payStatus"));
        if (!"FAIL".equals(st)) {
            throw new BusinessException("仅失败记录可标记重试");
        }
        jdbcTemplate.update(
            "update t_payment set pay_status='PENDING', update_time=now() where pay_id=?",
            payId
        );
    }

    // ==================== 乘客信息 ====================

    /**
     * 查询乘客列表（可按用户、姓名、证件号模糊筛选）。
     *
     * @param userId 用户 ID（可选）
     * @param passengerName 乘客姓名（可选，模糊匹配）
     * @param idNo 证件号（可选，模糊匹配）
     * @return 乘客列表，每行以 Map 形式返回
     */
    public List<Map<String, Object>> listPassengers(Long userId, String passengerName, String idNo) {
        StringBuilder sql = new StringBuilder(PASSENGER_LIST_SELECT + PASSENGER_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendPassengerListPredicates(sql, args, userId, passengerName, idNo);
        sql.append(" order by passenger_id desc");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    public Map<String, Object> listPassengersPaged(Long userId, String passengerName, String idNo, Integer page, Integer size) {
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 200);
        StringBuilder fromWhere = new StringBuilder(PASSENGER_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendPassengerListPredicates(fromWhere, args, userId, passengerName, idNo);
        Long total = jdbcTemplate.queryForObject("select count(*)" + fromWhere, Long.class, args.toArray());
        if (total == null) {
            total = 0L;
        }
        long offset = (long) (p - 1) * s;
        String dataSql = PASSENGER_LIST_SELECT + fromWhere + " order by passenger_id desc limit " + s + " offset " + offset;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(dataSql, args.toArray());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", rows);
        out.put("total", total);
        return out;
    }

    private static final String PASSENGER_LIST_SELECT =
        "select passenger_id as id, user_id as userId, passenger_name as passengerName, "
            + "cert_type as idType, cert_no as idNo, phone, gender, create_time as createTime ";

    private static final String PASSENGER_LIST_FROM = "from t_passenger where 1=1";

    private static void appendPassengerListPredicates(StringBuilder sql, List<Object> args, Long userId, String passengerName, String idNo) {
        if (userId != null) {
            sql.append(" and user_id = ?");
            args.add(userId);
        }
        if (passengerName != null && !passengerName.isBlank()) {
            sql.append(" and passenger_name like ?");
            args.add("%" + passengerName.trim() + "%");
        }
        if (idNo != null && !idNo.isBlank()) {
            sql.append(" and cert_no like ?");
            args.add("%" + idNo.trim() + "%");
        }
    }

    /**
     * 查询单个乘客详情。
     *
     * @param passengerId 乘客 ID
     * @return 乘客详情 Map
     * @throws BusinessException 当乘客不存在时抛出
     */
    public Map<String, Object> getPassenger(long passengerId) {
        try {
            return jdbcTemplate.queryForMap(
                "select passenger_id as id, user_id as userId, passenger_name as passengerName, "
                    + "cert_type as idType, cert_no as idNo, phone, gender, create_time as createTime "
                    + "from t_passenger where passenger_id = ?",
                passengerId
            );
        } catch (Exception e) {
            throw new BusinessException("乘客不存在");
        }
    }

    @Transactional
    /**
     * 更新乘客信息。
     *
     * @param passengerId 乘客 ID
     * @param body 请求参数 Map（包含 passengerName/idType/idNo/phone 等）
     * @throws BusinessException 当必填字段缺失或参数校验失败时抛出
     */
    public void updatePassenger(long passengerId, PassengerUpdateRequest body) {
        getPassenger(passengerId);
        String name = str(body.passengerName());
        String idType = str(body.idType());
        String idNo = str(body.idNo());
        String phone = str(body.phone());
        int gender = GenderUtil.normalizeGender(body.gender(), idNo);
        requireText(name, "姓名不能为空");
        requireText(idNo, "证件号不能为空");
        jdbcTemplate.update(
            "update t_passenger set passenger_name=?, cert_type=?, cert_no=?, phone=?, gender=?, update_time=now() where passenger_id=?",
            name, idType.isEmpty() ? "ID_CARD" : idType, idNo, phone.isEmpty() ? null : phone, gender, passengerId
        );
    }

    @Transactional
    /**
     * 删除乘客（删除前检查是否已关联机票订单）。
     *
     * @param passengerId 乘客 ID
     * @throws BusinessException 当乘客不存在或已关联机票订单时抛出
     */
    public void deletePassenger(long passengerId) {
        getPassenger(passengerId);
        Long cnt = jdbcTemplate.queryForObject(
            "select count(*) from t_flight_order where JSON_CONTAINS(passenger_ids, CAST(? AS JSON), '$')",
            Long.class,
            String.valueOf(passengerId)
        );
        if (cnt != null && cnt > 0) {
            throw new BusinessException("乘客已关联机票订单，无法删除");
        }
        jdbcTemplate.update("delete from t_passenger where passenger_id=?", passengerId);
    }

    // ==================== 行李托运管理 ====================

    public List<Map<String, Object>> listBaggageServices(Long userId, Long orderId, String status, Boolean oversized) {
        StringBuilder sql = new StringBuilder(BAGGAGE_LIST_SELECT + BAGGAGE_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendBaggageListPredicates(sql, args, userId, orderId, status, oversized);
        sql.append(" order by b.baggage_id desc");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    public Map<String, Object> listBaggageServicesPaged(
        Long userId,
        Long orderId,
        String status,
        Boolean oversized,
        Integer page,
        Integer size
    ) {
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 200);
        StringBuilder fromWhere = new StringBuilder(BAGGAGE_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendBaggageListPredicates(fromWhere, args, userId, orderId, status, oversized);
        Long total = jdbcTemplate.queryForObject("select count(*)" + fromWhere, Long.class, args.toArray());
        if (total == null) {
            total = 0L;
        }
        long offset = (long) (p - 1) * s;
        String dataSql = BAGGAGE_LIST_SELECT + fromWhere + " order by b.baggage_id desc limit " + s + " offset " + offset;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(dataSql, args.toArray());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", rows);
        out.put("total", total);
        return out;
    }

    private static final String BAGGAGE_LIST_SELECT =
        "select "
            + "b.baggage_id as id, b.apply_no as applyNo, b.order_id as orderId, b.user_id as userId, "
            + "u.username as username, b.flight_id as flightId, f.flight_no as flightNo, f.depart_time as departTime, "
            + "b.package_code as packageCode, b.package_name as packageName, "
            + "b.baggage_weight as baggageWeightKg, round(b.baggage_weight * 2, 1) as baggageWeightJin, "
            + "b.is_oversize as oversized, b.size_desc as sizeDesc, "
            + "b.package_price as packagePrice, b.total_amount as totalAmount, "
            + "b.service_status as status, b.contact_phone as contactPhone, b.remark as remark, "
            + "b.create_time as createTime, b.update_time as updateTime ";

    private static final String BAGGAGE_LIST_FROM =
        "from t_baggage_service b "
            + "left join t_user u on u.user_id = b.user_id "
            + "left join t_flight f on f.flight_id = b.flight_id "
            + "where 1=1";

    private static void appendBaggageListPredicates(
        StringBuilder sql,
        List<Object> args,
        Long userId,
        Long orderId,
        String status,
        Boolean oversized
    ) {
        if (userId != null) {
            sql.append(" and b.user_id = ?");
            args.add(userId);
        }
        if (orderId != null) {
            sql.append(" and b.order_id = ?");
            args.add(orderId);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" and b.service_status = ?");
            args.add(status.trim());
        }
        if (oversized != null) {
            sql.append(" and b.is_oversize = ?");
            args.add(oversized ? 1 : 0);
        }
    }

    @Transactional
    public long createBaggageService(BaggageServiceCreateRequest body) {
        Long orderId = parseLong(body.orderId(), "订单ID不能为空");
        Long userId = parseLong(body.userId(), "用户ID不能为空");
        String contactPhone = str(body.contactPhone());
        requireText(contactPhone, "联系电话不能为空");
        String packageCode = str(body.packageCode());
        BigDecimal weightKg = toDecimal(body.baggageWeightKg());
        int oversized = parseBoolean(body.oversized()) ? 1 : 0;
        String sizeDesc = str(body.sizeDesc());
        String remark = str(body.remark());
        String status = str(body.status());
        if (status.isBlank()) {
            status = "APPLIED";
        }
        validateBaggageStatus(status);
        validateBaggageWeight(weightKg);
        validateBaggageSize(sizeDesc, oversized == 1);

        List<Map<String, Object>> orders = jdbcTemplate.queryForList(
            "select order_id, user_id, flight_id from t_flight_order where order_id = ?",
            orderId
        );
        if (orders.isEmpty()) {
            throw new BusinessException("机票订单不存在");
        }
        Map<String, Object> order = orders.get(0);
        long orderUserId = ((Number) order.get("user_id")).longValue();
        if (orderUserId != userId) {
            throw new BusinessException("订单与用户不匹配");
        }
        long flightId = ((Number) order.get("flight_id")).longValue();

        Long activeCount = jdbcTemplate.queryForObject(
            "select count(*) from t_baggage_service where user_id=? and order_id=? and service_status in ('APPLIED','PAID')",
            Long.class,
            userId,
            orderId
        );
        if (activeCount != null && activeCount > 0) {
            throw new BusinessException("该订单已存在有效行李托运申请");
        }

        BigDecimal packagePrice = baggagePriceByWeight(weightKg);
        BigDecimal totalAmount = packagePrice;
        String packageName = packageCode.isBlank() ? (weightKg.stripTrailingZeros().toPlainString() + "kg 额外行李") : packageCode;
        String applyNo = "BGM" + DateTimeFormatter.ofPattern("yyyyMMddHHmmss").format(LocalDateTime.now())
            + ThreadLocalRandom.current().nextInt(100, 999);

        jdbcTemplate.update(
            "insert into t_baggage_service("
                + "apply_no, order_id, user_id, flight_id, package_code, package_name, baggage_weight, package_price, total_amount, "
                + "is_oversize, size_desc, service_status, contact_phone, remark, create_time, update_time"
                + ") values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,now(),now())",
            applyNo, orderId, userId, flightId, packageCode, packageName, weightKg, packagePrice, totalAmount,
            oversized, sizeDesc.isBlank() ? null : sizeDesc, status, contactPhone, remark.isBlank() ? null : remark
        );
        Long id = jdbcTemplate.queryForObject("select last_insert_id()", Long.class);
        return id == null ? 0L : id;
    }

    @Transactional
    public void updateBaggageService(long baggageId, BaggageServiceUpdateRequest body) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select baggage_id, service_status from t_baggage_service where baggage_id=?",
            baggageId
        );
        if (rows.isEmpty()) {
            throw new BusinessException("行李托运记录不存在");
        }
        String currentStatus = String.valueOf(rows.get(0).get("service_status"));
        if ("USED".equalsIgnoreCase(currentStatus)) {
            throw new BusinessException("已使用的行李托运记录不允许编辑");
        }

        BigDecimal weightKg = toDecimal(body.baggageWeightKg());
        int oversized = parseBoolean(body.oversized()) ? 1 : 0;
        String sizeDesc = str(body.sizeDesc());
        String contactPhone = str(body.contactPhone());
        String remark = str(body.remark());
        String status = str(body.status());

        validateBaggageWeight(weightKg);
        validateBaggageSize(sizeDesc, oversized == 1);
        if (!contactPhone.isBlank() && contactPhone.length() > 20) {
            throw new BusinessException("联系电话格式不正确");
        }
        if (!status.isBlank()) {
            validateBaggageStatus(status);
        } else {
            status = currentStatus;
        }

        jdbcTemplate.update(
            "update t_baggage_service set baggage_weight=?, package_price=?, total_amount=?, "
                + "is_oversize=?, size_desc=?, service_status=?, contact_phone=?, remark=?, update_time=now() "
                + "where baggage_id=?",
            weightKg,
            baggagePriceByWeight(weightKg),
            baggagePriceByWeight(weightKg),
            oversized,
            sizeDesc.isBlank() ? null : sizeDesc,
            status,
            contactPhone.isBlank() ? null : contactPhone,
            remark.isBlank() ? null : remark,
            baggageId
        );
    }

    @Transactional
    public void refundBaggageService(long baggageId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select baggage_id, order_id, flight_id, service_status from t_baggage_service where baggage_id=?",
            baggageId
        );
        if (rows.isEmpty()) {
            throw new BusinessException("行李托运记录不存在");
        }
        Map<String, Object> row = rows.get(0);
        String status = String.valueOf(row.get("service_status"));
        if ("USED".equalsIgnoreCase(status)) {
            throw new BusinessException("已使用的行李托运服务不支持退订");
        }
        if ("CANCELLED".equalsIgnoreCase(status) || "REFUNDED".equalsIgnoreCase(status)) {
            throw new BusinessException("该记录已退订或已退款");
        }
        Long orderId = ((Number) row.get("order_id")).longValue();
        Long flightId = ((Number) row.get("flight_id")).longValue();

        Long checkedCount = jdbcTemplate.queryForObject(
            "select count(*) from t_checkin where order_id=? and checkin_status='CHECKED'",
            Long.class,
            orderId
        );
        if (checkedCount != null && checkedCount > 0) {
            throw new BusinessException("订单已值机，行李托运服务不可退");
        }

        LocalDateTime departTime = jdbcTemplate.queryForObject(
            "select depart_time from t_flight where flight_id=?",
            LocalDateTime.class,
            flightId
        );
        if (departTime != null && departTime.isBefore(LocalDateTime.now())) {
            throw new BusinessException("航班已起飞，行李托运服务不可退");
        }

        jdbcTemplate.update(
            "update t_baggage_service set service_status='REFUNDED', update_time=now() where baggage_id=?",
            baggageId
        );
    }

    @Transactional
    public void deleteBaggageService(long baggageId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select service_status from t_baggage_service where baggage_id=?",
            baggageId
        );
        if (rows.isEmpty()) {
            throw new BusinessException("行李托运记录不存在");
        }
        String status = String.valueOf(rows.get(0).get("service_status"));
        if (!"CANCELLED".equalsIgnoreCase(status) && !"REFUNDED".equalsIgnoreCase(status)) {
            throw new BusinessException("仅已取消/已退款的记录可删除");
        }
        jdbcTemplate.update("delete from t_baggage_service where baggage_id=?", baggageId);
    }

    // ==================== 特殊旅客服务管理 ====================

    public List<Map<String, Object>> listSpecialPassengerServices(String serviceType, String status, String keyword) {
        StringBuilder sql = new StringBuilder(SPECIAL_PASSENGER_LIST_SELECT + SPECIAL_PASSENGER_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendSpecialPassengerListPredicates(sql, args, serviceType, status, keyword);
        sql.append(" order by s.service_id desc");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    public Map<String, Object> listSpecialPassengerServicesPaged(
        String serviceType,
        String status,
        String keyword,
        Integer page,
        Integer size
    ) {
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 200);
        StringBuilder fromWhere = new StringBuilder(SPECIAL_PASSENGER_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendSpecialPassengerListPredicates(fromWhere, args, serviceType, status, keyword);
        Long total = jdbcTemplate.queryForObject("select count(*)" + fromWhere, Long.class, args.toArray());
        if (total == null) {
            total = 0L;
        }
        long offset = (long) (p - 1) * s;
        String dataSql = SPECIAL_PASSENGER_LIST_SELECT + fromWhere + " order by s.service_id desc limit " + s + " offset " + offset;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(dataSql, args.toArray());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", rows);
        out.put("total", total);
        return out;
    }

    private static final String SPECIAL_PASSENGER_LIST_SELECT =
        "select s.service_id as id, s.service_no as serviceNo, s.order_id as orderId, o.order_no as orderNo, "
            + "s.user_id as userId, u.username as applicantName, s.service_type as serviceType, "
            + "s.passenger_info as passengerInfo, s.service_requirement as serviceRequirement, "
            + "s.material_urls as materialUrls, s.status as status, s.audit_opinion as auditOpinion, "
            + "s.audit_user_id as auditUserId, au.username as auditUsername, "
            + "s.apply_time as applyTime, s.audit_time as auditTime, s.create_time as createTime ";

    private static final String SPECIAL_PASSENGER_LIST_FROM =
        "from t_special_passenger_service s "
            + "left join t_flight_order o on o.order_id = s.order_id "
            + "left join t_user u on u.user_id = s.user_id "
            + "left join t_user au on au.user_id = s.audit_user_id "
            + "where 1=1";

    private static void appendSpecialPassengerListPredicates(
        StringBuilder sql,
        List<Object> args,
        String serviceType,
        String status,
        String keyword
    ) {
        if (serviceType != null && !serviceType.isBlank()) {
            sql.append(" and s.service_type = ?");
            args.add(serviceType.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" and s.status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" and (s.service_no like ? or o.order_no like ? or u.username like ?)");
            String kw = "%" + keyword.trim() + "%";
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
    }

    @Transactional
    public long createSpecialPassengerService(SpecialPassengerServiceCreateRequest body) {
        long orderId = parseLong(body.orderId(), "关联订单不能为空");
        long userId = parseLong(body.userId(), "申请人不能为空");
        String serviceType = str(body.serviceType());
        String passengerInfo = str(body.passengerInfo());
        String serviceRequirement = str(body.serviceRequirement());
        String materialUrls = str(body.materialUrls());
        requireText(serviceType, "服务类型不能为空");
        Long orderExists = jdbcTemplate.queryForObject("select count(*) from t_flight_order where order_id=?", Long.class, orderId);
        if (orderExists == null || orderExists == 0) {
            throw new BusinessException("关联订单不存在");
        }
        Long userExists = jdbcTemplate.queryForObject("select count(*) from t_user where user_id=?", Long.class, userId);
        if (userExists == null || userExists == 0) {
            throw new BusinessException("申请人不存在");
        }
        String serviceNo = "SPS" + DateTimeFormatter.ofPattern("yyyyMMddHHmmss").format(LocalDateTime.now())
            + ThreadLocalRandom.current().nextInt(100, 999);
        jdbcTemplate.update(
            "insert into t_special_passenger_service("
                + "service_no, order_id, user_id, service_type, passenger_info, service_requirement, material_urls, "
                + "status, apply_time, create_time, update_time"
                + ") values (?,?,?,?,?,?,?, 'PENDING', now(), now(), now())",
            serviceNo,
            orderId,
            userId,
            serviceType,
            passengerInfo.isBlank() ? null : passengerInfo,
            serviceRequirement.isBlank() ? null : serviceRequirement,
            materialUrls.isBlank() ? null : materialUrls
        );
        Long id = jdbcTemplate.queryForObject("select last_insert_id()", Long.class);
        return id == null ? 0L : id;
    }

    @Transactional
    public void updateSpecialPassengerService(long serviceId, SpecialPassengerServiceUpdateRequest body) {
        String serviceType = str(body.serviceType());
        String passengerInfo = str(body.passengerInfo());
        String serviceRequirement = str(body.serviceRequirement());
        String materialUrls = str(body.materialUrls());
        requireText(serviceType, "服务类型不能为空");
        int n = jdbcTemplate.update(
            "update t_special_passenger_service set service_type=?, passenger_info=?, service_requirement=?, "
                + "material_urls=?, update_time=now() where service_id=?",
            serviceType,
            passengerInfo.isBlank() ? null : passengerInfo,
            serviceRequirement.isBlank() ? null : serviceRequirement,
            materialUrls.isBlank() ? null : materialUrls,
            serviceId
        );
        if (n == 0) {
            throw new BusinessException("特殊旅客服务申请不存在");
        }
    }

    @Transactional
    public void auditSpecialPassengerService(long serviceId, String status, String opinion, String adminUsername) {
        String finalStatus = status == null ? "" : status.trim().toUpperCase();
        if (!"APPROVED".equals(finalStatus) && !"REJECTED".equals(finalStatus)) {
            throw new BusinessException("审核状态仅支持 APPROVED/REJECTED");
        }
        requireText(opinion, "审核意见不能为空");
        Long adminUserId = resolveAdminUserId(adminUsername);
        int n = jdbcTemplate.update(
            "update t_special_passenger_service set status=?, audit_opinion=?, audit_user_id=?, audit_time=now(), update_time=now() "
                + "where service_id=? and status='PENDING'",
            finalStatus,
            opinion.trim(),
            adminUserId,
            serviceId
        );
        if (n == 0) {
            throw new BusinessException("仅待审核状态可执行审核");
        }
    }

    // ==================== 酒店主数据 ====================

    /**
     * 查询酒店列表（可按酒店名、城市或星级筛选）。
     *
     * @param hotelName 酒店名称（可选，模糊匹配）
     * @param cityId 城市 ID（可选，精确匹配）
     * @param city 城市名称（可选，模糊匹配后映射到 cityId 列表）
     * @param starLevel 星级（可选，精确匹配）
     * @return 酒店列表，每行以 Map 形式返回（含 status/score/commentCount 等展示字段）
     */
    public List<Map<String, Object>> listHotels(String hotelName, Long cityId, String city, Integer starLevel) {
        java.util.List<Long> cityIdsByName = resolveCityIdsForHotelCityFilter(city);
        if (cityIdsByName != null && cityIdsByName.isEmpty()) {
            return java.util.List.of();
        }
        StringBuilder sql = new StringBuilder(HOTEL_LIST_SELECT + HOTEL_LIST_FROM);
        List<Object> args = new ArrayList<>();
        if (!appendHotelListPredicates(sql, args, hotelName, cityId, cityIdsByName, starLevel)) {
            return java.util.List.of();
        }
        sql.append(" order by h.hotel_id desc");
        List<Map<String, Object>> hotels = jdbcTemplate.queryForList(sql.toString(), args.toArray());
        enrichHotelRowsWithCityNames(hotels);
        return hotels;
    }

    public Map<String, Object> listHotelsPaged(String hotelName, Long cityId, String city, Integer starLevel, Integer page, Integer size) {
        java.util.List<Long> cityIdsByName = resolveCityIdsForHotelCityFilter(city);
        if (cityIdsByName != null && cityIdsByName.isEmpty()) {
            return emptyAdminPage();
        }
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 200);
        StringBuilder fromWhere = new StringBuilder(HOTEL_LIST_FROM);
        List<Object> args = new ArrayList<>();
        if (!appendHotelListPredicates(fromWhere, args, hotelName, cityId, cityIdsByName, starLevel)) {
            return emptyAdminPage();
        }
        Long total = jdbcTemplate.queryForObject("select count(*)" + fromWhere, Long.class, args.toArray());
        if (total == null) {
            total = 0L;
        }
        long offset = (long) (p - 1) * s;
        String dataSql = HOTEL_LIST_SELECT + fromWhere + " order by h.hotel_id desc limit " + s + " offset " + offset;
        List<Map<String, Object>> hotels = jdbcTemplate.queryForList(dataSql, args.toArray());
        enrichHotelRowsWithCityNames(hotels);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", hotels);
        out.put("total", total);
        return out;
    }

    private static final String HOTEL_LIST_SELECT =
        "select h.hotel_id as id, h.hotel_name as hotelName, h.city_id as cityId, "
            + "h.address, h.price, h.star_level as starLevel, "
            + "case when h.status = 1 then 'ENABLED' else 'DISABLED' end as status, "
            + "h.score as score, h.comment_count as commentCount, "
            + "h.create_time as createTime ";

    private static final String HOTEL_LIST_FROM = "from t_hotel h where 1=1";

    /** city 参数有值但无匹配城市时返回空列表；未按城市名筛选时为 null。 */
    private java.util.List<Long> resolveCityIdsForHotelCityFilter(String city) {
        if (city == null || city.isBlank()) {
            return null;
        }
        return jdbcTemplate.query(
            "select city_id from t_city where city_name like ?",
            (rs, i) -> rs.getLong(1),
            "%" + city.trim() + "%"
        );
    }

    /**
     * @return false 表示筛选条件矛盾（如 cityId 不在名称匹配集合内），结果应为空
     */
    private boolean appendHotelListPredicates(
        StringBuilder sql,
        List<Object> args,
        String hotelName,
        Long cityId,
        java.util.List<Long> cityIdsByName,
        Integer starLevel
    ) {
        if (hotelName != null && !hotelName.isBlank()) {
            sql.append(" and h.hotel_name like ?");
            args.add("%" + hotelName.trim() + "%");
        }
        if (cityId != null) {
            if (cityIdsByName != null && !cityIdsByName.contains(cityId)) {
                return false;
            }
            sql.append(" and h.city_id = ?");
            args.add(cityId);
        } else if (cityIdsByName != null) {
            String placeholders = String.join(",", java.util.Collections.nCopies(cityIdsByName.size(), "?"));
            sql.append(" and h.city_id in (" + placeholders + ")");
            args.addAll(cityIdsByName);
        }
        if (starLevel != null) {
            sql.append(" and h.star_level = ?");
            args.add(starLevel);
        }
        return true;
    }

    private void enrichHotelRowsWithCityNames(List<Map<String, Object>> hotels) {
        if (hotels.isEmpty()) {
            return;
        }
        java.util.Set<Long> cityIds = new java.util.HashSet<>();
        for (Map<String, Object> row : hotels) {
            Object cid = row.get("cityId");
            if (cid instanceof Number n) {
                cityIds.add(n.longValue());
            }
        }
        if (cityIds.isEmpty()) {
            return;
        }
        String placeholders = String.join(",", java.util.Collections.nCopies(cityIds.size(), "?"));
        List<Object> cityArgs = new ArrayList<>(cityIds);
        List<Map<String, Object>> cityRows = jdbcTemplate.queryForList(
            "select city_id as cityId, city_name as cityName from t_city where city_id in (" + placeholders + ")",
            cityArgs.toArray()
        );
        Map<Long, String> cityNameMap = new HashMap<>();
        for (Map<String, Object> cr : cityRows) {
            Object idObj = cr.get("cityId");
            Object nameObj = cr.get("cityName");
            if (idObj instanceof Number n) {
                cityNameMap.put(n.longValue(), nameObj == null ? null : String.valueOf(nameObj));
            }
        }
        for (Map<String, Object> row : hotels) {
            Object cid = row.get("cityId");
            if (cid instanceof Number n) {
                row.put("cityName", cityNameMap.get(n.longValue()));
            }
        }
    }

    private static Map<String, Object> emptyAdminPage() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", java.util.List.of());
        out.put("total", 0L);
        return out;
    }

    /**
     * 查询单个酒店详情。
     *
     * @param hotelId 酒店 ID
     * @return 酒店详情 Map
     * @throws BusinessException 当酒店不存在时抛出
     */
    public Map<String, Object> getHotel(long hotelId) {
        // 按要求：酒店主数据 from t_hotel 单表（不 JOIN）
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select h.hotel_id as id, h.hotel_name as hotelName, h.city_id as cityId, "
                + "h.address, h.price, h.star_level as starLevel, "
                + "case when h.status = 1 then 'ENABLED' else 'DISABLED' end as status, "
                + "h.score as score, h.comment_count as commentCount, "
                + "h.create_time as createTime "
                + "from t_hotel h where h.hotel_id=?",
            hotelId
        );
        if (rows.isEmpty()) {
            throw new BusinessException("酒店不存在");
        }
        Map<String, Object> row = rows.get(0);

        // cityName 单独查询，不 JOIN
        Object cid = row.get("cityId");
        if (cid instanceof Number n) {
            try {
                String cityName = jdbcTemplate.queryForObject(
                    "select city_name from t_city where city_id=?",
                    String.class,
                    n.longValue()
                );
                row.put("cityName", cityName);
            } catch (Exception ignored) {
                row.put("cityName", null);
            }
        }
        return row;
    }
    // ==================== 值机记录 ====================

    /**
     * 查询值机记录列表（可按订单/乘客/座位/值机状态筛选）。
     *
     * @param orderId 机票订单 ID（可选）
     * @param passengerName 乘客姓名（可选，模糊匹配）
     * @param seatNo 座位号（可选，模糊匹配）
     * @param status 值机状态（可选，如 CHECKED_IN/CHECKED/CANCELLED）
     * @return 值机记录列表，每行以 Map 形式返回（包含 passengerName/checkinTime 等）
     */
    public List<Map<String, Object>> listCheckins(Long orderId, String passengerName, String seatNo, String status) {
        StringBuilder sql = new StringBuilder(CHECKIN_LIST_SELECT + CHECKIN_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendCheckinListPredicates(sql, args, orderId, passengerName, seatNo, status);
        sql.append(" order by c.create_time desc");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    public Map<String, Object> listCheckinsPaged(
        Long orderId,
        String passengerName,
        String seatNo,
        String status,
        Integer page,
        Integer size
    ) {
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 200);
        StringBuilder fromWhere = new StringBuilder(CHECKIN_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendCheckinListPredicates(fromWhere, args, orderId, passengerName, seatNo, status);
        Long total = jdbcTemplate.queryForObject("select count(*)" + fromWhere, Long.class, args.toArray());
        if (total == null) {
            total = 0L;
        }
        long offset = (long) (p - 1) * s;
        String dataSql = CHECKIN_LIST_SELECT + fromWhere + " order by c.create_time desc limit " + s + " offset " + offset;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(dataSql, args.toArray());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", rows);
        out.put("total", total);
        return out;
    }

    private static final String CHECKIN_LIST_SELECT =
        "select c.checkin_id as id, c.order_id as orderId, c.passenger_id as passengerId, "
            + "p.passenger_name as passengerName, c.seat_no as seatNo, "
            + "case when checkin_status = 'CHECKED' then 'CHECKED_IN' else checkin_status end as status, "
            + "c.create_time as checkinTime ";

    private static final String CHECKIN_LIST_FROM =
        "from t_checkin c left join t_passenger p on p.passenger_id = c.passenger_id where 1=1";

    private static void appendCheckinListPredicates(
        StringBuilder sql,
        List<Object> args,
        Long orderId,
        String passengerName,
        String seatNo,
        String status
    ) {
        if (orderId != null) {
            sql.append(" and c.order_id = ?");
            args.add(orderId);
        }
        if (passengerName != null && !passengerName.isBlank()) {
            sql.append(" and p.passenger_name like ?");
            args.add("%" + passengerName.trim() + "%");
        }
        if (seatNo != null && !seatNo.isBlank()) {
            sql.append(" and c.seat_no like ?");
            args.add("%" + seatNo.trim() + "%");
        }
        if (status != null && !status.isBlank()) {
            if ("CHECKED_IN".equalsIgnoreCase(status)) {
                sql.append(" and c.checkin_status = 'CHECKED'");
            } else {
                sql.append(" and c.checkin_status = ?");
                args.add(status.trim());
            }
        }
    }

    /**
     * 查询单个值机记录详情。
     *
     * @param checkinId 值机记录 ID
     * @return 值机记录详情 Map
     * @throws BusinessException 当值机记录不存在时抛出
     */
    public Map<String, Object> getCheckin(long checkinId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select c.checkin_id as id, c.order_id as orderId, c.passenger_id as passengerId, "
                + "p.passenger_name as passengerName, c.seat_no as seatNo, c.checkin_status as checkinStatus, "
                + "c.create_time as checkinTime "
                + "from t_checkin c left join t_passenger p on p.passenger_id=c.passenger_id where c.checkin_id=?",
            checkinId
        );
        if (rows.isEmpty()) {
            throw new BusinessException("值机记录不存在");
        }
        return rows.get(0);
    }

    @Transactional
    /**
     * 取消值机记录（仅允许当前值机状态为 CHECKED）。
     * <p>
     * 若该订单下已无任何有效值机（CHECKED），将 {@code t_flight_order.order_status} 从 CHECKED_IN 恢复为 PAID，与前台取消值机语义一致。
     *
     * @param checkinId 值机记录 ID
     * @throws BusinessException 当状态不允许取消或记录不存在时抛出
     */
    public void cancelCheckin(long checkinId) {
        Map<String, Object> rec = getCheckin(checkinId);
        long orderId = toLong(rec.get("orderId"));
        if (orderId <= 0) {
            throw new BusinessException("值机记录缺少订单 ID");
        }
        int n = jdbcTemplate.update(
            "update t_checkin set checkin_status='CANCELLED', update_time=now() where checkin_id=? and checkin_status='CHECKED'",
            checkinId
        );
        if (n == 0) {
            throw new BusinessException("仅已值机状态可取消");
        }
        Long stillChecked = jdbcTemplate.queryForObject(
            "select count(*) from t_checkin where order_id = ? and checkin_status = 'CHECKED'",
            Long.class,
            orderId
        );
        if (stillChecked != null && stillChecked == 0L) {
            jdbcTemplate.update(
                "update t_flight_order set order_status = 'PAID', update_time = now() where order_id = ? and order_status = 'CHECKED_IN'",
                orderId
            );
        }
    }

    // ==================== 锁座监控 ====================

    /**
     * 查询锁座记录列表（可按航班/座位/锁座状态筛选）。
     *
     * @param flightId 航班 ID（可选）
     * @param seatNo 座位号（可选，模糊匹配）
     * @param status 锁座状态（可选，如 HELD/CONFIRMED/RELEASED/EXPIRED）
     * @return 锁座记录列表，每行以 Map 形式返回（含 expireTime/orderId 等）
     */
    public List<Map<String, Object>> listSeatHolds(Long flightId, String seatNo, String status) {
        StringBuilder sql = new StringBuilder(SEAT_HOLD_LIST_SELECT + SEAT_HOLD_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendSeatHoldListPredicates(sql, args, flightId, seatNo, status);
        sql.append(" order by create_time desc");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    public Map<String, Object> listSeatHoldsPaged(Long flightId, String seatNo, String status, Integer page, Integer size) {
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 200);
        StringBuilder fromWhere = new StringBuilder(SEAT_HOLD_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendSeatHoldListPredicates(fromWhere, args, flightId, seatNo, status);
        Long total = jdbcTemplate.queryForObject("select count(*)" + fromWhere, Long.class, args.toArray());
        if (total == null) {
            total = 0L;
        }
        long offset = (long) (p - 1) * s;
        String dataSql = SEAT_HOLD_LIST_SELECT + fromWhere + " order by create_time desc limit " + s + " offset " + offset;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(dataSql, args.toArray());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", rows);
        out.put("total", total);
        return out;
    }

    private static final String SEAT_HOLD_LIST_SELECT =
        "select hold_id as holdId, user_id as userId, flight_id as flightId, seat_no as seatNo, "
            + "status, expire_time as expireTime, order_id as orderId, create_time as createTime ";

    private static final String SEAT_HOLD_LIST_FROM = "from t_seat_hold where 1=1";

    private static void appendSeatHoldListPredicates(StringBuilder sql, List<Object> args, Long flightId, String seatNo, String status) {
        if (flightId != null) {
            sql.append(" and flight_id = ?");
            args.add(flightId);
        }
        if (seatNo != null && !seatNo.isBlank()) {
            sql.append(" and seat_no like ?");
            args.add("%" + seatNo.trim() + "%");
        }
        if (status != null && !status.isBlank()) {
            sql.append(" and status = ?");
            args.add(status.trim());
        }
    }

    // ==================== 候补队列 ====================

    /**
     * 查询候补队列列表（可按航班/用户/候补状态筛选）。
     *
     * @param flightId 航班 ID（可选）
     * @param userId 用户 ID（可选）
     * @param status 候补状态（可选，PENDING/SUCCESS/CANCELLED 等）
     * @return 候补队列列表，每行以 Map 形式返回（含 username/priority 等）
     */
    public List<Map<String, Object>> listWaitlists(Long flightId, Long userId, String status) {
        StringBuilder sql = new StringBuilder(WAITLIST_LIST_SELECT + WAITLIST_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendWaitlistListPredicates(sql, args, flightId, userId, status);
        sql.append(" order by w.priority asc, w.create_time asc");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    public Map<String, Object> listWaitlistsPaged(Long flightId, Long userId, String status, Integer page, Integer size) {
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 200);
        StringBuilder fromWhere = new StringBuilder(WAITLIST_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendWaitlistListPredicates(fromWhere, args, flightId, userId, status);
        Long total = jdbcTemplate.queryForObject("select count(*)" + fromWhere, Long.class, args.toArray());
        if (total == null) {
            total = 0L;
        }
        long offset = (long) (p - 1) * s;
        String dataSql = WAITLIST_LIST_SELECT + fromWhere + " order by w.priority asc, w.create_time asc limit " + s + " offset " + offset;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(dataSql, args.toArray());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", rows);
        out.put("total", total);
        return out;
    }

    private static final String WAITLIST_LIST_SELECT =
        "select w.waitlist_id as id, w.user_id as userId, u.username as username, "
            + "w.flight_id as flightId, w.priority as priority, w.waitlist_status as status, "
            + "w.create_time as createTime ";

    private static final String WAITLIST_LIST_FROM = "from t_waitlist w join t_user u on u.user_id = w.user_id where 1=1";

    private static void appendWaitlistListPredicates(StringBuilder sql, List<Object> args, Long flightId, Long userId, String status) {
        if (flightId != null) {
            sql.append(" and w.flight_id = ?");
            args.add(flightId);
        }
        if (userId != null) {
            sql.append(" and w.user_id = ?");
            args.add(userId);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" and w.waitlist_status = ?");
            args.add(status.trim());
        }
    }

    @Transactional
    /**
     * 释放指定锁座记录（将状态改为 RELEASED，并清空 order_id）。
     *
     * @param holdId 锁座 ID
     * @throws BusinessException 当数据库更新失败时（由底层 DataAccessException 转为错误响应）
     */
    public void releaseSeatHold(String holdId) {
        jdbcTemplate.update(
            "update t_seat_hold set status = 'RELEASED', order_id = null, update_time = now() where hold_id = ? and status = 'HELD'",
            holdId
        );
    }

    @Transactional
    /**
     * 取消候补记录（仅允许当前状态为 PENDING）。
     *
     * @param waitlistId 候补 ID
     * @throws BusinessException 当状态不允许取消或记录不存在时抛出
     */
    public void cancelWaitlist(long waitlistId) {
        jdbcTemplate.update(
            "update t_waitlist set waitlist_status = 'CANCELLED', update_time = now() where waitlist_id = ? and waitlist_status = 'PENDING'",
            waitlistId
        );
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

    private Long resolveAdminUserId(String username) {
        if (username == null || username.isBlank()) {
            return null;
        }
        List<Long> ids = jdbcTemplate.query(
            "select user_id from t_user where lower(username) = lower(?) limit 1",
            (rs, i) -> rs.getLong(1),
            username.trim()
        );
        return ids.isEmpty() ? null : ids.get(0);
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

    private static Long toLong(Object o) {
        if (o == null) {
            return null;
        }
        try {
            return Long.parseLong(String.valueOf(o).trim());
        } catch (Exception e) {
            return null;
        }
    }

    private static List<Long> parseLongIds(Object raw) {
        List<Long> ids = new ArrayList<>();
        if (raw == null) {
            return ids;
        }
        String[] arr = String.valueOf(raw).split("[^0-9]+");
        for (String item : arr) {
            if (item == null || item.isBlank()) {
                continue;
            }
            try {
                ids.add(Long.parseLong(item));
            } catch (Exception ignored) {
            }
        }
        return ids;
    }

    private static void validateBaggageWeight(BigDecimal weightKg) {
        if (weightKg == null) {
            throw new BusinessException("托运重量不能为空");
        }
        String value = weightKg.stripTrailingZeros().toPlainString();
        if (!"5".equals(value) && !"10".equals(value) && !"15".equals(value) && !"20".equals(value)) {
            throw new BusinessException("托运重量仅支持 5/10/15/20kg 阶梯");
        }
    }

    private static BigDecimal baggagePriceByWeight(BigDecimal weightKg) {
        String value = weightKg == null ? "" : weightKg.stripTrailingZeros().toPlainString();
        return switch (value) {
            case "5" -> new BigDecimal("120.00");
            case "10" -> new BigDecimal("210.00");
            case "15" -> new BigDecimal("300.00");
            case "20" -> new BigDecimal("380.00");
            default -> throw new BusinessException("托运重量仅支持 5/10/15/20kg 阶梯");
        };
    }

    private static void validateBaggageStatus(String status) {
        if ("APPLIED".equalsIgnoreCase(status)
            || "PAID".equalsIgnoreCase(status)
            || "USED".equalsIgnoreCase(status)
            || "CANCELLED".equalsIgnoreCase(status)
            || "REFUNDED".equalsIgnoreCase(status)) {
            return;
        }
        throw new BusinessException("行李服务状态不合法");
    }

    private static void validateBaggageSize(String sizeDesc, boolean oversized) {
        if (sizeDesc != null && sizeDesc.length() > 100) {
            throw new BusinessException("行李规格描述最多100字");
        }
        if (oversized && (sizeDesc == null || sizeDesc.isBlank())) {
            throw new BusinessException("大件行李需填写规格说明");
        }
    }
}
