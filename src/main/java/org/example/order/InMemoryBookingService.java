package org.example.order;

import org.example.common.BusinessException;
import org.example.flight.checkin.CheckinWindowPolicy;
import org.example.flight.checkin.CheckinWindowPolicy.CheckinOverride;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.stream.Collectors;
import java.util.regex.Pattern;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 机票预订核心业务服务：锁座、下单、模拟支付、候补、值机及过期锁座清理。
 * <p>
 * 持久化依赖 MySQL（{@link org.springframework.jdbc.core.JdbcTemplate}），主要涉及表：
 * {@code t_seat_hold}、{@code t_flight_order}、{@code t_flight}、{@code t_payment}、
 * {@code t_waitlist}、{@code t_checkin}。
 * 类名中的 InMemory 表示部分场景下存在内存兜底（例如候补写入数据库失败时回退到进程内队列），主链路仍以数据库为准。
 */
@Service
public class InMemoryBookingService {
    private static final Logger log = LoggerFactory.getLogger(InMemoryBookingService.class);

    /** 每分钟任务：单轮批大小（短事务） */
    private static final int COMPLETE_ORDERS_TICK_BATCH = 500;
    /** 每分钟任务：最多跑几轮（消化积压时多轮仍为独立短事务） */
    private static final int COMPLETE_ORDERS_TICK_MAX_ROUNDS = 5;
    /** 凌晨扫尾：每轮行数上限 */
    private static final int COMPLETE_ORDERS_NIGHT_BATCH = 1000;
    /** 凌晨扫尾：最多轮数（防止单次调度过久） */
    private static final int COMPLETE_ORDERS_NIGHT_MAX_ROUNDS = 2000;
    /*
     * OTA 预订选座占座状态在本系统中的语义（与 {@code t_seat_hold.status} 等一致）：
     *
     * 1) 预订选座时创建占座记录：HELD
     *    - 在支付时限内，座位对其他用户不可用
     * 2) 支付成功后固化座位：CONFIRMED
     *    - 与订单永久绑定，进入待出行/可值机阶段
     * 3) 值机成功后：CHECKED
     *    - 生成登机牌，座位进入已值机状态
     * 4) 超时未支付自动释放：EXPIRED
     *    - 定时任务回收 HELD，释放座位资源
     */
    private static final int ORDER_EXPIRE_MINUTES = 15;
    private static final int DEFAULT_FLIGHT_CAPACITY = 180;
    private static final Pattern SEAT_NO_PATTERN = Pattern.compile("^([0-9]{1,2})([A-Fa-f])$");
    /**
     * 订单列表/详情查询片段：{@code t_flight_order} 无 seat_no 字段，
     * 展示座位优先取已值机 {@code t_checkin}，否则取 {@code t_seat_hold}。
     */
    private static final String SQL_ORDER_ROW =
        "select o.order_id,o.order_no,o.user_id,o.flight_id,o.order_status,o.total_amount,o.create_time,o.pay_time,o.ticket_no,o.expire_time,o.passenger_ids,o.cabin_type, "
            + "(select f.depart_time from t_flight f where f.flight_id = o.flight_id limit 1) as depart_time, "
            + "(select f.arrive_time from t_flight f where f.flight_id = o.flight_id limit 1) as arrive_time, "
            + "(select f.flight_no from t_flight f where f.flight_id = o.flight_id limit 1) as flight_no, "
            + "(select min(h.hold_id) from t_seat_hold h where h.order_id = o.order_id "
            + " and h.status in ('HELD','CONFIRMED')) as hold_id, "
            + "coalesce( "
            + "  (select group_concat(distinct upper(trim(c.seat_no)) order by c.passenger_id separator ' / ') "
            + "   from t_checkin c where c.order_id = o.order_id and c.checkin_status = 'CHECKED'), "
            + "  (select group_concat(distinct upper(trim(h.seat_no)) order by h.hold_id separator ' / ') "
            + "   from t_seat_hold h where h.order_id = o.order_id and h.status in ('HELD','CONFIRMED')) "
            + ") as seat_no "
            + "from t_flight_order o ";

    /** 锁座内存兜底（数据库不可用时 findHoldById 回退） */
    private final Map<String, HoldRecord> holds = new ConcurrentHashMap<>();
    /** 订单内存兜底（查询异常时 getOrder/myOrders 回退） */
    private final Map<Long, BookingOrder> orders = new ConcurrentHashMap<>();
    /** 候补内存兜底（DB 插入失败时 joinWaitlist 使用） */
    private final Map<Long, List<WaitlistRecord>> waitlistsByFlight = new ConcurrentHashMap<>();
    private final JdbcTemplate jdbcTemplate;

    public InMemoryBookingService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 锁座：向 {@code t_seat_hold} 插入 HELD 记录，过期时间约 15 分钟。
     * 若唯一键冲突（同航班同座位已被占用），尝试复用 RELEASED/EXPIRED 行；否则提示用户换座。
     */
    public HoldRecord holdSeat(Long userId, Long flightId, String seatNo, String sourceType) {
        // 生成锁座流水号（作为 t_seat_hold 主键）
        String holdId = UUID.randomUUID().toString().replace("-", "");
        // 座位号为空时随机分配；默认状态 HELD，15 分钟后过期
        ensureFlightHasInventory(flightId);
        HoldRecord hold = new HoldRecord(holdId, userId, flightId, seatNo == null ? randomSeatNo() : seatNo, BookingEnums.SeatHoldStatus.HELD, sourceType,
            LocalDateTime.now().plusMinutes(10), null);
        try {
            // 首次尝试插入锁座记录（依赖 uk_flight_seat 防并发抢同一座位）
            int insert = jdbcTemplate.update(
                "insert into t_seat_hold(hold_id,user_id,flight_id,seat_no,status,source_type,expire_time,order_id,create_time,update_time) " +
                    "values(?,?,?,?,?,?,?,null,now(),now())",
                hold.holdId, hold.userId, hold.flightId, hold.seatNo, hold.status, hold.sourceType, hold.expireAt
            );
            if (insert == 0) {
                throw new BusinessException("锁座失败");
            }
        } catch (org.springframework.dao.DuplicateKeyException dup) {
            // 若座位已有历史记录且状态已释放/过期，则复用该行并重新锁定给当前用户
            int reused = jdbcTemplate.update(
                "update t_seat_hold set hold_id = ?, user_id = ?, status = 'HELD', source_type = ?, expire_time = ?, order_id = null, update_time = now() " +
                    "where flight_id = ? and seat_no = ? and status in (?,?)",
                hold.holdId, hold.userId, hold.sourceType, hold.expireAt, hold.flightId, hold.seatNo,
                BookingEnums.SeatHoldStatus.RELEASED, BookingEnums.SeatHoldStatus.EXPIRED
            );
            if (reused == 0) {
                throw new BusinessException("该座位已被占用，请重新选择");
            }
        } catch (Exception ex) {
            // 数据库落库失败属于核心链路错误，不能静默兜底
            throw new BusinessException("锁座写入数据库失败：" + ex.getMessage());
        }
        return hold;
    }

    /**
     * 同一航班一次锁定多座：单事务，任一座位失败则整批回滚。
     */
    @Transactional(rollbackFor = Exception.class)
    public List<HoldRecord> holdSeats(Long userId, Long flightId, List<String> seatNos, String sourceType) {
        if (seatNos == null || seatNos.isEmpty()) {
            throw new BusinessException("座位列表不能为空");
        }
        if (seatNos.size() > 9) {
            throw new BusinessException("单次锁座不超过 9 个座位");
        }
        List<String> normalized = seatNos.stream()
            .filter(Objects::nonNull)
            .map(s -> s.trim().toUpperCase(Locale.ROOT))
            .filter(s -> !s.isEmpty())
            .distinct()
            .toList();
        if (normalized.size() != seatNos.size()) {
            throw new BusinessException("座位列表存在重复或空项");
        }
        List<HoldRecord> out = new ArrayList<>(normalized.size());
        for (String seatNo : normalized) {
            out.add(holdSeat(userId, flightId, seatNo, sourceType));
        }
        return out;
    }

    /**
     * 根据有效锁座创建机票订单：校验锁座归属与状态后写入 {@code t_flight_order}，
     * 并将 {@code t_seat_hold} 绑定 order_id（保持 HELD，待支付成功后再转 CONFIRMED）。
     */
    public BookingOrder createOrderFromHold(Long userId, String holdId, List<Long> passengerIds, String cabinType, BigDecimal requestAmount) {
        // 1) 读取锁座并校验“存在 + 状态为 HELD + 锁座归属当前用户”
        HoldRecord hold = findHoldById(holdId);
        if (hold == null || !BookingEnums.SeatHoldStatus.HELD.equals(hold.status) || hold.userId.longValue() != userId) {
            throw new BusinessException("锁座不存在或不可用");
        }
        if (passengerIds == null || passengerIds.isEmpty()) {
            throw new BusinessException("请至少选择一名乘客");
        }
        if (passengerIds.size() != 1) {
            throw new BusinessException("单个锁座仅支持一名乘客；多位乘客请使用批量锁座后通过 holdIds 下单");
        }
        // 2) 计算订单应付金额（优先航班票价，其次前端入参）
        BigDecimal amount = resolveOrderAmount(hold.flightId, requestAmount);
        // 3) 创建机票订单（t_flight_order，初始状态 CREATED）
        decrementInventoryOrThrow(hold.flightId);
        validatePassengerIds(userId, passengerIds);
        Long dbOrderId;
        try {
            dbOrderId = insertFlightOrderOrThrow(userId, hold.flightId, passengerIds, cabinType, amount);
        } catch (RuntimeException ex) {
            incrementInventory(hold.flightId);
            throw ex;
        }
        // 前端订单列表/支付页期望状态为 CREATED/PENDING/PAID/CANCELLED
        BookingOrder order = new BookingOrder(dbOrderId, userId, hold.flightId, hold.holdId, hold.seatNo, BookingEnums.OrderStatus.CREATED, amount, null);
        order.id = order.orderId;
        order.amount = order.totalAmount;
        order.expireTime = LocalDateTime.now().plusMinutes(ORDER_EXPIRE_MINUTES);
        order.passengerIds = toJsonArray(passengerIds);
        order.cabinType = normalizeCabinType(cabinType);
        hold.orderId = dbOrderId;
        // 4) 把锁座与订单绑定：保持 HELD，等待支付成功后再固化为 CONFIRMED
        jdbcTemplate.update(
            "update t_seat_hold set order_id = ?, status = ?, update_time = now() where hold_id = ?",
            dbOrderId, BookingEnums.SeatHoldStatus.HELD, hold.holdId
        );
        return order;
    }

    /**
     * 多锁座对应多乘客：{@code holdIds} 与 {@code passengerIds} 数量须一致；所有锁座须为同一航班、同一用户、状态 HELD 且未绑定订单。
     */
    @Transactional(rollbackFor = Exception.class)
    public BookingOrder createOrderFromHolds(Long userId, List<String> holdIds, List<Long> passengerIds, String cabinType, BigDecimal requestAmount) {
        if (holdIds == null || holdIds.isEmpty()) {
            throw new BusinessException("holdIds 不能为空");
        }
        if (passengerIds == null || passengerIds.isEmpty()) {
            throw new BusinessException("请至少选择一名乘客");
        }
        if (holdIds.size() != passengerIds.size()) {
            throw new BusinessException("锁座数量与乘客数量须一致");
        }
        List<HoldRecord> holds = new ArrayList<>(holdIds.size());
        for (String rawId : holdIds) {
            if (rawId == null || rawId.isBlank()) {
                throw new BusinessException("锁座 ID 无效");
            }
            HoldRecord h = findHoldById(rawId.trim());
            if (h == null || !BookingEnums.SeatHoldStatus.HELD.equals(h.status) || h.userId.longValue() != userId) {
                throw new BusinessException("锁座不存在或不可用");
            }
            if (h.orderId != null) {
                throw new BusinessException("锁座已关联订单，无法重复下单");
            }
            holds.add(h);
        }
        Long flightId = holds.get(0).flightId;
        for (HoldRecord h : holds) {
            if (!Objects.equals(flightId, h.flightId)) {
                throw new BusinessException("所选锁座不属于同一航班");
            }
        }
        Set<String> seatKeys = holds.stream()
            .map(h -> h.seatNo == null ? "" : h.seatNo.trim().toUpperCase(Locale.ROOT))
            .collect(Collectors.toSet());
        if (seatKeys.size() != holds.size()) {
            throw new BusinessException("存在重复座位锁座");
        }

        BigDecimal unit = resolveOrderAmount(flightId, requestAmount);
        BigDecimal amount = unit.multiply(BigDecimal.valueOf(passengerIds.size())).setScale(2, RoundingMode.HALF_UP);

        decrementInventoryOrThrow(flightId);
        validatePassengerIds(userId, passengerIds);
        Long dbOrderId;
        try {
            dbOrderId = insertFlightOrderOrThrow(userId, flightId, passengerIds, cabinType, amount);
        } catch (RuntimeException ex) {
            incrementInventory(flightId);
            throw ex;
        }
        String seatSummary = holds.stream()
            .map(h -> h.seatNo.trim().toUpperCase(Locale.ROOT))
            .sorted()
            .collect(Collectors.joining(" / "));
        BookingOrder order = new BookingOrder(
            dbOrderId, userId, flightId, holds.get(0).holdId, seatSummary, BookingEnums.OrderStatus.CREATED, amount, null
        );
        order.id = order.orderId;
        order.amount = order.totalAmount;
        order.expireTime = LocalDateTime.now().plusMinutes(ORDER_EXPIRE_MINUTES);
        order.passengerIds = toJsonArray(passengerIds);
        order.cabinType = normalizeCabinType(cabinType);
        for (HoldRecord h : holds) {
            h.orderId = dbOrderId;
            jdbcTemplate.update(
                "update t_seat_hold set order_id = ?, status = ?, update_time = now() where hold_id = ?",
                dbOrderId, BookingEnums.SeatHoldStatus.HELD, h.holdId
            );
        }
        return order;
    }

    /**
     * 模拟支付：以 {@code paymentNo} 为幂等键查 {@code t_payment}；成功则订单 PAID 并写支付成功记录，
     * 失败则订单 CANCELLED、释放锁座；已 PAID 或已存在支付单则直接返回当前订单视图。
     */
    public BookingOrder pay(Long userId, Long orderId, String paymentNo, String payType, boolean success) {
        // 先校验订单归属与支付单号合法性
        validatePayType(payType);
        BookingOrder order = findOrder(userId, orderId);
        if (order == null) {
            throw new BusinessException("订单不存在");
        }
        if (paymentNo == null || paymentNo.isBlank()) {
            throw new BusinessException("paymentNo 不能为空");
        }
        if (isOrderExpired(order)) {
            order.status = BookingEnums.OrderStatus.CANCELLED;
            jdbcTemplate.update(
                "update t_flight_order set order_status = ?, cancel_reason = ?, update_time = now() where order_id = ? and order_status = ?",
                BookingEnums.OrderStatus.CANCELLED,
                "支付超时自动取消",
                orderId,
                BookingEnums.OrderStatus.CREATED
            );
            jdbcTemplate.update(
                "update t_seat_hold set status = ?, order_id = null, update_time = now() where order_id = ? and status in (?,?)",
                BookingEnums.SeatHoldStatus.EXPIRED,
                orderId,
                BookingEnums.SeatHoldStatus.HELD,
                BookingEnums.SeatHoldStatus.CONFIRMED
            );
            incrementInventory(order.flightId);
            throw new BusinessException("订单已过期，请重新下单");
        }
        // 以 paymentNo 做幂等：已处理过的支付请求直接返回当前订单视图
        String existedPayStatus = findPaymentStatus(paymentNo);
        if (existedPayStatus != null) {
            BookingOrder refreshed = findOrder(userId, orderId);
            return refreshed != null ? refreshed : order;
        }
        if (BookingEnums.OrderStatus.PAID.equals(order.status)) {
            return order;
        }
        HoldRecord hold = order.holdId == null ? null : findHoldById(order.holdId);
        if (success) {
            // 支付成功：订单置 PAID，写 t_payment 成功记录，锁座固化为 CONFIRMED
            order.status = BookingEnums.OrderStatus.PAID;
            order.paidAt = LocalDateTime.now();
            tryUpdateOrderPayStatus(orderId, BookingEnums.OrderStatus.PAID);
            tryInsertPayment(orderId, paymentNo, order.totalAmount, payType, BookingEnums.PayStatus.SUCCESS);
            jdbcTemplate.update(
                "update t_seat_hold set status = ?, update_time = now() where order_id = ? and status = ?",
                BookingEnums.SeatHoldStatus.CONFIRMED,
                orderId,
                BookingEnums.SeatHoldStatus.HELD
            );
            if (hold != null) {
                hold.status = BookingEnums.SeatHoldStatus.CONFIRMED;
            }
        } else {
            // 支付失败：订单仍保留 CREATED（可重试），仅写入失败支付记录
            order.status = BookingEnums.OrderStatus.CREATED;
            tryInsertPayment(orderId, paymentNo, order.totalAmount, payType, BookingEnums.PayStatus.FAIL);
        }
        return order;
    }

    /**
     * 候补入队：写入 {@code t_waitlist}（PENDING）。若因唯一约束或数据库异常失败，则回退到进程内候补队列以保证接口可用。
     */
    public WaitlistRecord joinWaitlist(Long userId, Long flightId, Integer priority) {
        Integer finalPriority = priority == null ? 100 : priority;
        try {
            jdbcTemplate.update(
                "insert into t_waitlist(user_id, flight_id, priority, waitlist_status, create_time, update_time) values(?,?,?,?,now(),now())",
                userId, flightId, finalPriority, "PENDING"
            );
            Long waitlistId = jdbcTemplate.queryForObject(
                "select waitlist_id from t_waitlist where user_id = ? and flight_id = ? order by waitlist_id desc limit 1",
                Long.class, userId, flightId
            );
            return new WaitlistRecord(String.valueOf(waitlistId), userId, flightId, "PENDING", finalPriority, LocalDateTime.now(), null, null);
        } catch (Exception ex) {
            WaitlistRecord record = new WaitlistRecord(UUID.randomUUID().toString().replace("-", ""), userId, flightId, "APPLIED",
                finalPriority, LocalDateTime.now(), null, null);
            waitlistsByFlight.computeIfAbsent(flightId, k -> new ArrayList<>()).add(record);
            waitlistsByFlight.get(flightId).sort(Comparator.comparingInt(w -> w.priority));
            return record;
        }
    }

    /**
     * 候补晋升：取该航班下优先级最高的 PENDING 候补，为其锁座并创建机票订单，候补状态改为 SUCCESS。
     */
    public Map<String, Object> promoteNextWaitlist(Long flightId) {
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select waitlist_id, user_id, flight_id, priority from t_waitlist " +
                    "where flight_id = ? and waitlist_status = 'PENDING' order by priority asc, create_time asc limit 1",
                flightId
            );
            if (rows.isEmpty()) {
                return Map.of("msg", "无可晋升候补");
            }
            Map<String, Object> row = rows.get(0);
            Long waitlistId = ((Number) row.get("waitlist_id")).longValue();
            Long userId = ((Number) row.get("user_id")).longValue();
            HoldRecord hold = holdSeat(userId, flightId, null, "WAITLIST_PROMOTION");
            BookingOrder order = createOrderFromHold(userId, hold.holdId, List.of(), "ECONOMY", new BigDecimal("599.00"));
            jdbcTemplate.update(
                "update t_waitlist set waitlist_status = 'SUCCESS', update_time = now() where waitlist_id = ?",
                waitlistId
            );
            WaitlistRecord record = new WaitlistRecord(String.valueOf(waitlistId), userId, flightId, "SUCCESS",
                ((Number) row.get("priority")).intValue(), LocalDateTime.now(), hold.holdId, order.orderId);
            return Map.of("waitlist", record, "hold", hold, "order", order);
        } catch (Exception ex) {
            List<WaitlistRecord> list = waitlistsByFlight.getOrDefault(flightId, List.of());
            for (WaitlistRecord item : list) {
                if ("APPLIED".equals(item.status)) {
                    HoldRecord hold = holdSeat(item.userId, flightId, null, "WAITLIST_PROMOTION");
                    BookingOrder order = createOrderFromHold(item.userId, hold.holdId, List.of(), "ECONOMY", new BigDecimal("599.00"));
                    item.status = "PROMOTED_WAIT_PAY";
                    item.promotedHoldId = hold.holdId;
                    item.promotedOrderId = order.orderId;
                    return Map.of("waitlist", item, "hold", hold, "order", order);
                }
            }
            return Map.of("msg", "无可晋升候补");
        }
    }

    /** 按订单 ID 查询（数据库优先，失败时读内存 orders） */
    public BookingOrder getOrder(Long orderId) {
        try {
            return jdbcTemplate.queryForObject(
                SQL_ORDER_ROW + "where o.order_id = ?",
                (rs, rowNum) -> {
                    BookingOrder bo = new BookingOrder(
                        rs.getLong("order_id"),
                        rs.getLong("user_id"),
                        rs.getLong("flight_id"),
                        rs.getString("hold_id"),
                        rs.getString("seat_no"),
                        rs.getString("order_status"),
                        rs.getBigDecimal("total_amount"),
                        rs.getTimestamp("pay_time") == null ? null : rs.getTimestamp("pay_time").toLocalDateTime()
                    );
                    bo.id = bo.orderId;
                    bo.amount = bo.totalAmount;
                    bo.createTime = rs.getTimestamp("create_time") == null ? null : rs.getTimestamp("create_time").toLocalDateTime();
                    bo.payTime = bo.paidAt;
                    bo.expireTime = rs.getTimestamp("expire_time") == null ? null : rs.getTimestamp("expire_time").toLocalDateTime();
                    bo.passengerIds = rs.getString("passenger_ids");
                    bo.cabinType = rs.getString("cabin_type");
                    bo.orderNo = rs.getString("order_no");
                    bo.ticketNo = rs.getString("ticket_no");
                    bo.flightNo = rs.getString("flight_no");
                    bo.departTime = rs.getTimestamp("depart_time") == null ? null : rs.getTimestamp("depart_time").toLocalDateTime();
                    bo.arriveTime = rs.getTimestamp("arrive_time") == null ? null : rs.getTimestamp("arrive_time").toLocalDateTime();
                    return bo;
                },
                orderId
            );
        } catch (Exception ex) {
            return orders.get(orderId);
        }
    }

    /** 当前用户维度的订单详情，不存在则抛业务异常 */
    public BookingOrder getOrderForUser(Long userId, Long orderId) {
        BookingOrder order = findOrder(userId, orderId);
        if (order == null) {
            throw new BusinessException("订单不存在");
        }
        return order;
    }

    /** 当前用户订单详情（含乘客与支付记录） */
    public Map<String, Object> getOrderDetailForUser(Long userId, Long orderId) {
        BookingOrder order = getOrderForUser(userId, orderId);
        Map<String, Object> detail = new HashMap<>();
        detail.put("id", order.id);
        detail.put("orderId", order.orderId);
        detail.put("orderNo", order.orderNo);
        detail.put("flightId", order.flightId);
        detail.put("flightNo", order.flightNo);
        detail.put("seatNo", order.seatNo);
        detail.put("status", order.status);
        detail.put("amount", order.amount);
        detail.put("totalAmount", order.totalAmount);
        detail.put("createTime", order.createTime);
        detail.put("payTime", order.payTime);
        detail.put("expireTime", order.expireTime);
        detail.put("ticketNo", order.ticketNo);
        detail.put("cabinType", order.cabinType);
        detail.put("departTime", order.departTime);
        detail.put("arriveTime", order.arriveTime);
        putRebookFlightContext(detail, order.flightId);

        List<Long> passengerIds = parsePassengerIds(order.passengerIds);
        List<Map<String, Object>> passengers = passengerIds.isEmpty()
            ? List.of()
            : queryPassengersByIds(userId, passengerIds);
        List<Map<String, Object>> payments = jdbcTemplate.queryForList(
            "select pay_id as payId, pay_no as payNo, pay_amount as payAmount, pay_type as payType, pay_status as payStatus, pay_time as payTime " +
                "from t_payment where order_type = 'FLIGHT' and order_id = ? order by pay_id desc",
            orderId
        );
        detail.put("passengers", passengers);
        detail.put("payments", payments);
        return detail;
    }

    /**
     * 改签预填：从 {@code t_flight} 带出城市、起降机场（若库表含机场列）与计划出发日期。
     */
    private void putRebookFlightContext(Map<String, Object> detail, Long flightId) {
        if (flightId == null) {
            return;
        }
        try {
            Map<String, Object> fc = jdbcTemplate.queryForMap(
                "select departure_city_id as departureCityId, arrive_city_id as arriveCityId, "
                    + "departure_airport_id as departureAirportId, arrive_airport_id as arriveAirportId, "
                    + "date_format(depart_time, '%Y-%m-%d') as flightDepartDate from t_flight where flight_id = ?",
                flightId
            );
            copyRebookFlightFields(detail, fc);
        } catch (Exception ex) {
            try {
                Map<String, Object> fc = jdbcTemplate.queryForMap(
                    "select departure_city_id as departureCityId, arrive_city_id as arriveCityId, "
                        + "date_format(depart_time, '%Y-%m-%d') as flightDepartDate from t_flight where flight_id = ?",
                    flightId
                );
                copyRebookFlightFields(detail, fc);
            } catch (Exception ignored) {
            }
        }
    }

    private static void copyRebookFlightFields(Map<String, Object> detail, Map<String, Object> fc) {
        for (String k : List.of("departureCityId", "arriveCityId", "flightDepartDate", "departureAirportId", "arriveAirportId")) {
            if (fc.containsKey(k) && fc.get(k) != null) {
                detail.put(k, fc.get(k));
            }
        }
    }

    /** 用户取消订单：仅允许 CREATED/PENDING 状态，取消后释放锁座 */
    public BookingOrder cancelOrderForUser(Long userId, Long orderId, String cancelReason) {
        BookingOrder order = findOrder(userId, orderId);
        if (order == null) {
            throw new BusinessException("订单不存在");
        }
        if (!BookingEnums.OrderStatus.CREATED.equals(order.status)) {
            throw new BusinessException("当前订单状态不允许取消");
        }
        order.status = BookingEnums.OrderStatus.CANCELLED;
        jdbcTemplate.update(
            "update t_flight_order set order_status = ?, cancel_reason = ?, update_time = now() where order_id = ? and user_id = ?",
            BookingEnums.OrderStatus.CANCELLED,
            normalizeReason(cancelReason, "用户主动取消"),
            orderId,
            userId
        );
        incrementInventory(order.flightId);
        jdbcTemplate.update(
            "update t_seat_hold set status = ?, order_id = null, update_time = now() where order_id = ? and status in (?,?)",
            BookingEnums.SeatHoldStatus.RELEASED,
            orderId,
            BookingEnums.SeatHoldStatus.HELD,
            BookingEnums.SeatHoldStatus.CONFIRMED
        );
        return order;
    }

    /** 用户申请退票：已支付或已值机订单；已值机时同步取消值机记录。 */
    public BookingOrder refundOrderForUser(Long userId, Long orderId, String refundReason) {
        BookingOrder order = findOrder(userId, orderId);
        if (order == null) {
            throw new BusinessException("订单不存在");
        }
        if (!BookingEnums.OrderStatus.PAID.equals(order.status)
            && !BookingEnums.OrderStatus.CHECKED_IN.equals(order.status)) {
            throw new BusinessException("仅已支付或已值机订单可退票");
        }
        if (BookingEnums.OrderStatus.CHECKED_IN.equals(order.status)) {
            try {
                jdbcTemplate.update(
                    "update t_checkin set checkin_status = ?, update_time = now() where order_id = ? and checkin_status = ?",
                    BookingEnums.CheckinStatus.CANCELLED,
                    orderId,
                    BookingEnums.CheckinStatus.CHECKED
                );
            } catch (Exception ignored) {
            }
        }
        order.status = BookingEnums.OrderStatus.REFUNDED;
        try {
            int updated = jdbcTemplate.update(
                "update t_flight_order set order_status = ?, refund_reason = ?, refund_time = now(), update_time = now() " +
                    "where order_id = ? and user_id = ? and order_status in (?, ?)",
                BookingEnums.OrderStatus.REFUNDED,
                normalizeReason(refundReason, "用户申请退票"),
                orderId,
                userId,
                BookingEnums.OrderStatus.PAID,
                BookingEnums.OrderStatus.CHECKED_IN
            );
            if (updated == 0) {
                throw new BusinessException("退票失败：订单状态已变更");
            }
            incrementInventory(order.flightId);
            jdbcTemplate.update(
                "update t_payment set pay_status = ?, update_time = now() where order_type = 'FLIGHT' and order_id = ? and pay_status = ?",
                BookingEnums.PayStatus.FAIL,
                orderId,
                BookingEnums.PayStatus.SUCCESS
            );
        } catch (Exception e) {
            throw new BusinessException("退票失败：" + e.getMessage());
        }
        return order;
    }

    /** 当前用户的机票订单列表（含拼接后的座位号展示逻辑） */
    public Collection<BookingOrder> myOrders(Long userId, String status) {
        try {
            StringBuilder sql = new StringBuilder(SQL_ORDER_ROW + "where o.user_id = ?");
            List<Object> args = new ArrayList<>();
            args.add(userId);
            if (status != null && !status.isBlank()) {
                sql.append(" and o.order_status = ?");
                args.add(status.trim());
            }
            sql.append(" order by o.create_time desc");
            return jdbcTemplate.query(
                sql.toString(),
                (rs, rowNum) -> {
                    BookingOrder bo = new BookingOrder(
                        rs.getLong("order_id"),
                        rs.getLong("user_id"),
                        rs.getLong("flight_id"),
                        rs.getString("hold_id"),
                        rs.getString("seat_no"),
                        rs.getString("order_status"),
                        rs.getBigDecimal("total_amount"),
                        rs.getTimestamp("pay_time") == null ? null : rs.getTimestamp("pay_time").toLocalDateTime()
                    );
                    bo.id = bo.orderId;
                    bo.amount = bo.totalAmount;
                    bo.createTime = rs.getTimestamp("create_time") == null ? null : rs.getTimestamp("create_time").toLocalDateTime();
                    bo.payTime = bo.paidAt;
                    bo.expireTime = rs.getTimestamp("expire_time") == null ? null : rs.getTimestamp("expire_time").toLocalDateTime();
                    bo.passengerIds = rs.getString("passenger_ids");
                    bo.cabinType = rs.getString("cabin_type");
                    bo.orderNo = rs.getString("order_no");
                    bo.ticketNo = rs.getString("ticket_no");
                    bo.flightNo = rs.getString("flight_no");
                    bo.departTime = rs.getTimestamp("depart_time") == null ? null : rs.getTimestamp("depart_time").toLocalDateTime();
                    bo.arriveTime = rs.getTimestamp("arrive_time") == null ? null : rs.getTimestamp("arrive_time").toLocalDateTime();
                    return bo;
                },
                args.toArray()
            );
        } catch (Exception ex) {
            return orders.values().stream()
                .filter(o -> Objects.equals(o.userId, userId))
                .filter(o -> status == null || status.isBlank() || status.equals(o.status))
                .toList();
        }
    }

    /** 当前用户候补记录列表 */
    public List<WaitlistRecord> myWaitlist(Long userId) {
        try {
            return jdbcTemplate.query(
                "select waitlist_id, user_id, flight_id, priority, waitlist_status, create_time from t_waitlist where user_id = ? order by waitlist_id desc",
                (rs, rowNum) -> new WaitlistRecord(
                    String.valueOf(rs.getLong("waitlist_id")),
                    rs.getLong("user_id"),
                    rs.getLong("flight_id"),
                    rs.getString("waitlist_status"),
                    rs.getInt("priority"),
                    rs.getTimestamp("create_time").toLocalDateTime(),
                    null,
                    null
                ),
                userId
            );
        } catch (Exception ex) {
            return waitlistsByFlight.values().stream()
                .flatMap(Collection::stream)
                .filter(x -> Objects.equals(x.userId, userId))
                .toList();
        }
    }

    /**
     * 换座：仅已支付且本人订单；通过 {@code t_checkin} 唯一键 (order_id, passenger_id) 做 upsert。
     */
    public String changeSeat(Long userId, Long orderId, Long passengerId, String newSeatNo) {
        BookingOrder order = findOrder(userId, orderId);
        if (order == null || !Objects.equals(order.userId, userId)) {
            throw new BusinessException("订单不存在");
        }
        if (!BookingEnums.OrderStatus.PAID.equals(order.status)
            && !BookingEnums.OrderStatus.CHECKED_IN.equals(order.status)) {
            throw new BusinessException("仅已支付或已值机本人订单可换座");
        }
        if (newSeatNo == null || newSeatNo.isBlank()) {
            throw new BusinessException("新座位号不能为空");
        }
        List<Long> pids = parsePassengerIds(order.passengerIds);
        if (passengerId == null || !pids.contains(passengerId)) {
            throw new BusinessException("乘客不在当前订单中");
        }
        ensureCheckinWindow(order.flightId);
        validateSeatForCheckin(order, passengerId, newSeatNo);
        String normalized = newSeatNo.trim().toUpperCase(Locale.ROOT);
        try {
            jdbcTemplate.update(
                "insert into t_checkin(order_id, passenger_id, seat_no, checkin_status, create_time, update_time) " +
                    "values(?,?,?, ?,now(),now()) " +
                    "on duplicate key update seat_no = values(seat_no), checkin_status = values(checkin_status), update_time = now()",
                orderId, passengerId, normalized, BookingEnums.CheckinStatus.CHECKED
            );
        } catch (Exception ex) {
            throw new BusinessException("值机落库失败，请检查 t_checkin 表结构");
        }
        return normalized;
    }

    /**
     * 网上值机：仅允许「已支付且尚未进入终态」的订单；已值机、行程结束、退票、取消等一律拒绝（先于时间窗校验，提示更明确）。
     */
    private void assertOrderEligibleForStartCheckin(BookingOrder order) {
        if (order == null) {
            return;
        }
        String s = order.status;
        if (BookingEnums.OrderStatus.COMPLETED.equals(s)) {
            throw new BusinessException("该订单行程已结束，无法办理值机");
        }
        if (BookingEnums.OrderStatus.CHECKED_IN.equals(s)) {
            throw new BusinessException("该订单已办理网上值机，无需重复办理");
        }
        if (BookingEnums.OrderStatus.REFUNDED.equals(s)) {
            throw new BusinessException("该订单已退票，无法办理值机");
        }
        if (BookingEnums.OrderStatus.CANCELLED.equals(s)) {
            throw new BusinessException("该订单已取消，无法办理值机");
        }
        if (BookingEnums.OrderStatus.CREATED.equals(s)) {
            throw new BusinessException("订单尚未支付，请先完成支付后再办理值机");
        }
        if (!BookingEnums.OrderStatus.PAID.equals(s)) {
            throw new BusinessException("当前订单状态不可办理值机");
        }
    }

    /**
     * 开始值机：订单须已支付；座位优先用入参，否则用订单展示座位，再否则随机生成；写入/更新 {@code t_checkin}。
     * <p>
     * 订单状态：仅当当前 {@code t_flight_order.order_status = PAID} 时，才把订单更新为 {@code CHECKED_IN}（SQL 里 where 子句限制）。
     * 因此同一订单第一名乘客值机后订单即为已值机；后续乘客再值机只增改 {@code t_checkin}，不再重复改订单状态。
     */
    public Map<String, Object> startCheckin(Long userId, Long orderId, Long passengerId, String seatNo) {
        BookingOrder order = findOrder(userId, orderId);
        if (order == null || !Objects.equals(order.userId, userId)) {
            throw new BusinessException("订单不存在");
        }
        assertOrderEligibleForStartCheckin(order);
        List<Long> pids = parsePassengerIds(order.passengerIds);
        if (passengerId == null || !pids.contains(passengerId)) {
            throw new BusinessException("乘客不在当前订单中");
        }
        ensureCheckinWindow(order.flightId);

        String finalSeatNo = (seatNo == null || seatNo.isBlank()) ? order.seatNo : seatNo;
        if (finalSeatNo == null || finalSeatNo.isBlank()) {
            finalSeatNo = pickFirstAvailableSeatInCabin(order);
        }
        validateSeatForCheckin(order, passengerId, finalSeatNo);
        finalSeatNo = finalSeatNo.trim().toUpperCase(Locale.ROOT);
        String gateNo = generateGateNo(order.flightId);
        String boardingPassUrl = generateBoardingPassUrl(order.orderId, passengerId, finalSeatNo);
        try {
            jdbcTemplate.update(
                "insert into t_checkin(order_id, passenger_id, seat_no, boarding_pass_url, gate_no, checkin_status, create_time, update_time) " +
                    "values(?,?,?,?,?, ?,now(),now()) " +
                    "on duplicate key update seat_no = values(seat_no), boarding_pass_url = values(boarding_pass_url), gate_no = values(gate_no), " +
                    "checkin_status = values(checkin_status), update_time = now()",
                orderId, passengerId, finalSeatNo, boardingPassUrl, gateNo, BookingEnums.CheckinStatus.CHECKED
            );
            // 仅 PAID -> CHECKED_IN：多乘客订单只在首次值机时命中；避免把 REFUNDED 等误改成 CHECKED_IN
            jdbcTemplate.update(
                "update t_flight_order set order_status = ?, update_time = now() where order_id = ? and user_id = ? and order_status = ?",
                BookingEnums.OrderStatus.CHECKED_IN,
                orderId,
                userId,
                BookingEnums.OrderStatus.PAID
            );
            return Map.of(
                "orderId", orderId,
                "passengerId", passengerId,
                "seatNo", finalSeatNo,
                "checkinStatus", BookingEnums.CheckinStatus.CHECKED,
                "boardingPassUrl", boardingPassUrl,
                "gateNo", gateNo,
                "cabinType", normalizeCabinType(order.cabinType)
            );
        } catch (Exception ex) {
            throw new BusinessException("值机失败，请检查 t_checkin / t_passenger 数据");
        }
    }

    /** 查询某订单下值机记录（供前端列表展示） */
    public List<Map<String, Object>> getCheckinByOrder(Long userId, Long orderId) {
        BookingOrder order = findOrder(userId, orderId);
        if (order == null || !Objects.equals(order.userId, userId)) {
            throw new BusinessException("订单不存在");
        }
        try {
            // 前端 Checkin.vue 期望字段：
            // id/orderId/passengerId/seatNo/status/checkinTime
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select " +
                    "c.checkin_id as id, " +
                    "c.order_id as orderId, " +
                    "c.passenger_id as passengerId, " +
                    "c.seat_no as seatNo, " +
                    "c.boarding_pass_url as boardingPassUrl, " +
                    "c.gate_no as gateNo, " +
                    "case when c.checkin_status = ? then ? else c.checkin_status end as status, " +
                    "c.create_time as checkinTime, " +
                    "o.cabin_type as cabinType " +
                    "from t_checkin c " +
                    "join t_flight_order o on o.order_id = c.order_id " +
                    "where c.order_id = ? order by c.checkin_id desc",
                BookingEnums.CheckinStatus.CHECKED,
                BookingEnums.OrderStatus.CHECKED_IN,
                orderId
            );
            Map<String, Object> flightBrief = fetchFlightBrief(order.flightId);
            for (Map<String, Object> row : rows) {
                Object rawCabin = row.get("cabinType");
                row.put("cabinType", normalizeCabinType(rawCabin == null ? null : String.valueOf(rawCabin)));
                row.putAll(flightBrief);
            }
            return rows;
        } catch (Exception ex) {
            throw new BusinessException("查询值机记录失败");
        }
    }

    /**
     * 值机座位图：3-3 过道布局语义字段 + 舱位分区 + 特殊座位标记；
     * 已占座位仅来自锁座/值机数据。返回结构为 Map：seats、flight、orderCabin、passenger（可选）。
     */
    public Map<String, Object> getSeatMapByOrder(Long userId, Long orderId, Long passengerId) {
        BookingOrder order = findOrder(userId, orderId);
        if (order == null || !Objects.equals(order.userId, userId)) {
            throw new BusinessException("订单不存在");
        }
        int totalSeats = DEFAULT_FLIGHT_CAPACITY;
        Set<String> occupied = new HashSet<>(loadOccupiedSeatNos(order.flightId));
        String currentSeat = order.seatNo == null ? null : order.seatNo.trim().toUpperCase(Locale.ROOT);
        if (currentSeat != null) {
            occupied.remove(currentSeat);
        }

        String orderCabin = normalizeCabinType(order.cabinType);
        List<Map<String, Object>> seats = new ArrayList<>();
        int maxRow = (int) Math.ceil(totalSeats / 6.0);
        for (int r = 1; r <= maxRow; r++) {
            for (char c = 'A'; c <= 'F'; c++) {
                String seatNo = (r + String.valueOf(c)).toUpperCase(Locale.ROOT);
                String cabin = cabinForRow(r);
                boolean exitRow = r == 12 || r == 21;
                String special = specialSeatLabel(r, c);
                String status = occupied.contains(seatNo) ? "OCCUPIED" : "AVAILABLE";
                if (currentSeat != null && currentSeat.equalsIgnoreCase(seatNo)) {
                    status = "CURRENT";
                }
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("seatNo", seatNo);
                m.put("row", r);
                m.put("col", String.valueOf(Character.toUpperCase(c)));
                m.put("cabin", cabin);
                m.put("exitRow", exitRow);
                m.put("specialType", special);
                m.put("status", status);
                seats.add(m);
                if (seats.size() >= totalSeats) {
                    break;
                }
            }
            if (seats.size() >= totalSeats) {
                break;
            }
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("seats", seats);
        payload.put("flight", fetchFlightBrief(order.flightId));
        payload.put("orderCabin", orderCabin);
        if (passengerId != null) {
            payload.put("passenger", buildPassengerSeatContext(userId, passengerId, order));
        }
        String windowMsg = evaluateCheckinWindow(order.flightId);
        payload.put("checkinEligible", windowMsg == null);
        payload.put("checkinWindowMessage", windowMsg == null ? "" : windowMsg);
        return payload;
    }

    /** 预订阶段按航班查询座位图（用于可视化选座） */
    public Map<String, Object> getSeatMapByFlight(Long flightId, String cabinType) {
        ensureFlightHasInventory(flightId);
        Set<String> occupied = new HashSet<>(loadOccupiedSeatNos(flightId));
        String targetCabin = normalizeCabinType(cabinType);
        List<Map<String, Object>> seats = new ArrayList<>();
        int maxRow = (int) Math.ceil(DEFAULT_FLIGHT_CAPACITY / 6.0);
        for (int r = 1; r <= maxRow; r++) {
            for (char c = 'A'; c <= 'F'; c++) {
                String seatNo = (r + String.valueOf(c)).toUpperCase(Locale.ROOT);
                String cabin = cabinForRow(r);
                boolean exitRow = r == 12 || r == 21;
                String special = specialSeatLabel(r, c);
                String status = occupied.contains(seatNo) ? "OCCUPIED" : "AVAILABLE";
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("seatNo", seatNo);
                m.put("row", r);
                m.put("col", String.valueOf(Character.toUpperCase(c)));
                m.put("cabin", cabin);
                m.put("exitRow", exitRow);
                m.put("specialType", special);
                m.put("status", status);
                seats.add(m);
                if (seats.size() >= DEFAULT_FLIGHT_CAPACITY) {
                    break;
                }
            }
            if (seats.size() >= DEFAULT_FLIGHT_CAPACITY) {
                break;
            }
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("seats", seats);
        payload.put("flight", fetchFlightBrief(flightId));
        payload.put("cabin", targetCabin);
        return payload;
    }

    private Set<String> loadOccupiedSeatNos(Long flightId) {
        Set<String> occupied = new HashSet<>();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select upper(trim(seat_no)) as seat_no from t_seat_hold where flight_id = ? and status in (?,?) " +
                "union select upper(trim(seat_no)) as seat_no from t_checkin c join t_flight_order o on o.order_id = c.order_id " +
                "where o.flight_id = ? and c.checkin_status = ?",
            flightId,
            BookingEnums.SeatHoldStatus.HELD,
            BookingEnums.SeatHoldStatus.CONFIRMED,
            flightId,
            BookingEnums.CheckinStatus.CHECKED
        );
        for (Map<String, Object> row : rows) {
            Object seat = row.get("seat_no");
            if (seat != null && !String.valueOf(seat).isBlank()) {
                occupied.add(String.valueOf(seat).toUpperCase(Locale.ROOT));
            }
        }
        return occupied;
    }

    /** 行号对应舱位分区：1-2 头等，3-5 商务，其余经济（共 30 行 * 6 = 180 座） */
    private String cabinForRow(int row) {
        if (row <= 2) {
            return "FIRST";
        }
        if (row <= 5) {
            return "BUSINESS";
        }
        return "ECONOMY";
    }

    private String specialSeatLabel(int row, char col) {
        char u = Character.toUpperCase(col);
        if (row == 12 || row == 21) {
            return "EXIT";
        }
        if (row == 8 && (u == 'D' || u == 'E' || u == 'F')) {
            return "BABY";
        }
        if (row == 30 && (u == 'A' || u == 'F')) {
            return "ACCESSIBLE";
        }
        return "";
    }

    private Map<String, Object> fetchFlightBrief(Long flightId) {
        Map<String, Object> m = new LinkedHashMap<>();
        try {
            Map<String, Object> row = jdbcTemplate.queryForMap(
                "select f.flight_no as flightNo, " +
                    "f.depart_time as departTime, f.arrive_time as arriveTime, " +
                    "dc.city_name as departureCityName, ac.city_name as arrivalCityName " +
                    "from t_flight f " +
                    "join t_city dc on dc.city_id = f.departure_city_id " +
                    "join t_city ac on ac.city_id = f.arrive_city_id " +
                    "where f.flight_id = ? limit 1",
                flightId
            );
            m.put("flightNo", row.get("flightNo"));
            m.put("departureCityName", row.get("departureCityName"));
            m.put("arrivalCityName", row.get("arrivalCityName"));
            LocalDateTime depart = toLocalDateTime(row.get("departTime"));
            LocalDateTime arrive = toLocalDateTime(row.get("arriveTime"));
            m.put("departTime", depart == null ? null : depart.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
            m.put("arriveTime", arrive == null ? null : arrive.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
            if (depart != null) {
                LocalDateTime boarding = depart.minusMinutes(40);
                m.put("boardingTime", boarding.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
            } else {
                m.put("boardingTime", null);
            }
        } catch (Exception ignored) {
            m.put("flightNo", null);
            m.put("departureCityName", null);
            m.put("arrivalCityName", null);
            m.put("departTime", null);
            m.put("arriveTime", null);
            m.put("boardingTime", null);
        }
        return m;
    }

    private LocalDateTime toLocalDateTime(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof LocalDateTime ldt) {
            return ldt;
        }
        if (v instanceof java.sql.Timestamp ts) {
            return ts.toLocalDateTime();
        }
        if (v instanceof java.util.Date d) {
            return LocalDateTime.ofInstant(d.toInstant(), java.time.ZoneId.systemDefault());
        }
        return null;
    }

    private Map<String, Object> buildPassengerSeatContext(Long userId, Long passengerId, BookingOrder order) {
        Map<String, Object> ctx = new LinkedHashMap<>();
        ctx.put("passengerId", passengerId);
        List<Long> pids = parsePassengerIds(order.passengerIds);
        if (!pids.contains(passengerId)) {
            ctx.put("error", "该乘客不在当前订单中");
            return ctx;
        }
        List<Map<String, Object>> list = queryPassengersByIds(userId, List.of(passengerId));
        if (list.isEmpty()) {
            ctx.put("error", "未找到乘客信息");
            return ctx;
        }
        Map<String, Object> p = list.get(0);
        ctx.put("passengerName", p.get("passengerName"));
        ctx.put("certNo", p.get("certNo"));
        Integer age = estimateAgeFromCert(String.valueOf(p.getOrDefault("certNo", "")));
        ctx.put("age", age);
        boolean eligibleExit = age != null && age >= 18 && age <= 70;
        ctx.put("eligibleExitSeat", eligibleExit);
        return ctx;
    }

    private Integer estimateAgeFromCert(String certNo) {
        if (certNo == null) {
            return null;
        }
        String digits = certNo.replaceAll("\\D", "");
        if (digits.length() != 18) {
            return null;
        }
        String birth = digits.substring(6, 14);
        try {
            LocalDate birthDate = LocalDate.parse(birth, DateTimeFormatter.ofPattern("yyyyMMdd"));
            return Period.between(birthDate, LocalDate.now()).getYears();
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private void validateSeatForCheckin(BookingOrder order, Long passengerId, String seatNoRaw) {
        if (seatNoRaw == null || seatNoRaw.isBlank()) {
            return;
        }
        String seatNo = seatNoRaw.trim().toUpperCase(Locale.ROOT);
        Matcher m = SEAT_NO_PATTERN.matcher(seatNo);
        if (!m.matches()) {
            throw new BusinessException("座位号格式不正确，示例：12A");
        }
        int row = Integer.parseInt(m.group(1));
        String seatCabin = cabinForRow(row);
        String orderCabin = normalizeCabinType(order.cabinType);
        if (!orderCabin.equals(seatCabin)) {
            throw new BusinessException("所选座位不属于购票舱位区域（当前订单舱位：" + orderCabin + "）");
        }
        Set<String> occupied = loadOccupiedSeatNos(order.flightId);
        String current = order.seatNo == null ? null : order.seatNo.trim().toUpperCase(Locale.ROOT);
        if (current != null) {
            occupied.remove(current);
        }
        try {
            String curCheckin = jdbcTemplate.queryForObject(
                "select upper(trim(seat_no)) from t_checkin where order_id = ? and passenger_id = ? and checkin_status = ? limit 1",
                String.class,
                order.orderId,
                passengerId,
                BookingEnums.CheckinStatus.CHECKED
            );
            if (curCheckin != null) {
                occupied.remove(curCheckin);
            }
        } catch (Exception ignored) {
            // 首次值机前可能无记录
        }
        if (occupied.contains(seatNo)) {
            throw new BusinessException("该座位已被占用，请重新选择");
        }
        if (row == 12 || row == 21) {
            if (passengerId == null) {
                throw new BusinessException("选择安全出口座位前请先指定乘客");
            }
            Map<String, Object> ctx = buildPassengerSeatContext(order.userId, passengerId, order);
            if (ctx.containsKey("error")) {
                throw new BusinessException(String.valueOf(ctx.get("error")));
            }
            Object ok = ctx.get("eligibleExitSeat");
            if (!Boolean.TRUE.equals(ok)) {
                throw new BusinessException("安全出口座位仅适合年满 18 周岁且不超过 70 周岁、身体健康的旅客");
            }
        }
    }

    /** 预选座位：支付后、值机前可更新该订单座位锁定记录 */
    public Map<String, Object> preSelectSeat(Long userId, Long orderId, String seatNo) {
        if (seatNo == null || seatNo.isBlank()) {
            throw new BusinessException("座位号不能为空");
        }
        BookingOrder order = findOrder(userId, orderId);
        if (order == null) {
            throw new BusinessException("订单不存在");
        }
        if (!BookingEnums.OrderStatus.PAID.equals(order.status)) {
            throw new BusinessException("仅已支付订单可预选座位");
        }
        List<Map<String, Object>> existing = jdbcTemplate.queryForList(
            "select hold_id from t_seat_hold where order_id = ? limit 1",
            orderId
        );
        if (existing.isEmpty()) {
            throw new BusinessException("未找到可更新的锁座记录");
        }
        Object holdIdObj = existing.get(0).get("hold_id");
        if (holdIdObj == null) {
            throw new BusinessException("锁座记录无效");
        }
        try {
            jdbcTemplate.update(
                "update t_seat_hold set seat_no = ?, status = 'CONFIRMED', update_time = now() where hold_id = ?",
                seatNo.trim().toUpperCase(),
                String.valueOf(holdIdObj)
            );
        } catch (DuplicateKeyException ex) {
            throw new BusinessException("该座位已被占用，请重新选择");
        }
        return Map.of("orderId", orderId, "seatNo", seatNo.trim().toUpperCase(), "status", "CONFIRMED");
    }

    /** 管理端：某航班候补队列（含用户名、状态映射为前端枚举） */
    public List<Map<String, Object>> listWaitlistByFlight(Long flightId) {
        try {
            return jdbcTemplate.queryForList(
                // 前端 Admin.vue 期望字段：
                // id/userId/username/flightId/priority/status/createTime
                "select " +
                    "w.waitlist_id as id, " +
                    "w.user_id as userId, " +
                    "u.username as username, " +
                    "w.flight_id as flightId, " +
                    "w.priority as priority, " +
                    "case " +
                    "  when w.waitlist_status = 'PENDING' then 'WAITING' " +
                    "  when w.waitlist_status = 'SUCCESS' then 'PROMOTED' " +
                    "  else 'CANCELLED' " +
                    "end as status, " +
                    "w.create_time as createTime " +
                    "from t_waitlist w " +
                    "join t_user u on u.user_id = w.user_id " +
                    "where w.flight_id = ? " +
                    "order by w.priority asc, w.create_time asc",
                flightId
            );
        } catch (Exception ex) {
            return List.of();
        }
    }

    /**
     * 用户取消值机：将对应乘客的 {@code t_checkin} 置为 CANCELLED。
     * <p>
     * 订单状态同步：管理端列表读的是 {@code t_flight_order.order_status}。若取消后本订单下已无任何
     * {@code checkin_status = CHECKED} 的记录，则把订单从 {@code CHECKED_IN} 恢复为 {@code PAID}，
     * 否则界面会一直显示「已值机」而与值机明细不一致。
     */
    public Map<String, Object> cancelCheckin(Long userId, Long orderId, Long passengerId) {
        BookingOrder order = findOrder(userId, orderId);
        if (order == null || !Objects.equals(order.userId, userId)) {
            throw new BusinessException("订单不存在");
        }
        try {
            int updated = jdbcTemplate.update(
                "update t_checkin set checkin_status = ?, update_time = now() where order_id = ? and passenger_id = ?",
                BookingEnums.CheckinStatus.CANCELLED, orderId, passengerId
            );
            if (updated == 0) {
                throw new BusinessException("未找到可取消的值机记录");
            }
            Long stillChecked = jdbcTemplate.queryForObject(
                "select count(*) from t_checkin where order_id = ? and checkin_status = ?",
                Long.class,
                orderId,
                BookingEnums.CheckinStatus.CHECKED
            );
            if (stillChecked != null && stillChecked == 0L) {
                jdbcTemplate.update(
                    "update t_flight_order set order_status = ?, update_time = now() where order_id = ? and user_id = ? and order_status = ?",
                    BookingEnums.OrderStatus.PAID,
                    orderId,
                    userId,
                    BookingEnums.OrderStatus.CHECKED_IN
                );
                BookingOrder mem = orders.get(orderId);
                if (mem != null) {
                    mem.status = BookingEnums.OrderStatus.PAID;
                }
            }
            return Map.of("orderId", orderId, "passengerId", passengerId, "checkinStatus", BookingEnums.CheckinStatus.CANCELLED);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException("取消值机失败");
        }
    }

    /**
     * 定时任务调用：释放已过期的 HELD 锁座，并将关联的未支付机票订单一并取消，避免僵尸单。
     */
    public void releaseExpiredHolds() {
        LocalDateTime now = LocalDateTime.now();
        try {
            // 先取消已关联的未支付订单，再释放锁（避免库里有“永远待支付”的僵尸单）
            List<Map<String, Object>> expiredOrders = jdbcTemplate.queryForList(
                "select order_id, flight_id from t_flight_order where order_status = ? and expire_time < now()",
                BookingEnums.OrderStatus.CREATED
            );
            jdbcTemplate.update(
                "update t_flight_order set order_status = ?, cancel_reason = ?, update_time = now() where order_status = ? and expire_time < now()",
                BookingEnums.OrderStatus.CANCELLED,
                "支付超时自动取消",
                BookingEnums.OrderStatus.CREATED
            );
            jdbcTemplate.update(
                "update t_seat_hold set status = ?, order_id = null, update_time = now() "
                    + "where (status = ? and expire_time < now()) or (status = ? and order_id in (select order_id from t_flight_order where order_status = ?))",
                BookingEnums.SeatHoldStatus.EXPIRED,
                BookingEnums.SeatHoldStatus.HELD,
                BookingEnums.SeatHoldStatus.CONFIRMED,
                BookingEnums.OrderStatus.CANCELLED
            );
            for (Map<String, Object> row : expiredOrders) {
                Object flightIdObj = row.get("flight_id");
                if (flightIdObj instanceof Number n) {
                    incrementInventory(n.longValue());
                }
            }
        } catch (Exception ignored) {
        }
        for (HoldRecord hold : holds.values()) {
            if (BookingEnums.SeatHoldStatus.HELD.equals(hold.status) && hold.expireAt.isBefore(now)) {
                hold.status = BookingEnums.SeatHoldStatus.EXPIRED;
                if (hold.orderId != null) {
                    BookingOrder order = orders.get(hold.orderId);
                    if (order != null && !BookingEnums.OrderStatus.PAID.equals(order.status)) {
                        order.status = BookingEnums.OrderStatus.CANCELLED;
                    }
                }
            }
        }
    }

    /**
     * 将「已支付 / 已值机且关联航班计划到达时间已过」的机票订单置为 {@link BookingEnums.OrderStatus#COMPLETED}。
     * <p>
     * 使用 {@code t_flight.arrive_time}（非起飞时间）作为行程结束锚点；仅 {@code PAID}/{@code CHECKED_IN}；
     * 仅有效航班 {@code f.status = 1}。按主键分批 {@code LIMIT}，每轮独立更新、事务短；同一订单重复执行幂等（已是 {@code COMPLETED} 不会被选中）。
     * 排除：已写退票原因但尚未写入 {@code refund_time} 的订单（预留「退票审核中」）；以及存在机票支付流水且
     * {@code pay_status} 为退款中类状态（若库中暂无该枚举值，子查询恒为假，不影响现有数据）。
     * <p>
     * 定时策略见 {@link BookingController}：分钟级少量轮次 + 每日凌晨大批量扫尾。
     */
    public void completeOrdersAfterFlightArrival() {
        completeOrdersAfterFlightArrival(COMPLETE_ORDERS_TICK_MAX_ROUNDS, COMPLETE_ORDERS_TICK_BATCH);
    }

    /**
     * 航班落地后订单完结：多轮分批更新，返回本轮累计影响行数。
     *
     * @param maxRounds 最多执行几轮（每轮最多更新 batchSize 行）
     * @param batchSize 每轮上限，建议 500～1000
     * @return 实际更新的订单行数之和
     */
    public int completeOrdersAfterFlightArrival(int maxRounds, int batchSize) {
        if (maxRounds <= 0 || batchSize <= 0) {
            return 0;
        }
        int cap = Math.min(batchSize, 2000);
        String sql =
            "update t_flight_order o "
                + "inner join ( "
                + "  select o2.order_id from t_flight_order o2 "
                + "  inner join t_flight f2 on f2.flight_id = o2.flight_id "
                + "  where o2.order_status in (?, ?) "
                + "    and f2.status = 1 "
                + "    and f2.arrive_time < now() "
                + "    and not (o2.refund_reason is not null and o2.refund_time is null) "
                + "    and not exists (select 1 from t_payment p where p.order_type = 'FLIGHT' and p.order_id = o2.order_id "
                + "      and upper(trim(p.pay_status)) in ('REFUNDING','REFUND_PENDING','PART_REFUND')) "
                + "  order by o2.order_id asc limit ? "
                + ") pick on pick.order_id = o.order_id "
                + "set o.order_status = ?, o.update_time = now()";
        int total = 0;
        try {
            for (int i = 0; i < maxRounds; i++) {
                int n = jdbcTemplate.update(
                    sql,
                    BookingEnums.OrderStatus.PAID,
                    BookingEnums.OrderStatus.CHECKED_IN,
                    cap,
                    BookingEnums.OrderStatus.COMPLETED
                );
                total += n;
                if (n < cap) {
                    break;
                }
            }
            if (total > 0) {
                log.info("completeOrdersAfterFlightArrival: updated {} order row(s), maxRounds={}, batchSize={}", total, maxRounds, cap);
            }
        } catch (Exception ex) {
            log.warn("completeOrdersAfterFlightArrival failed: {}", ex.toString());
        }
        return total;
    }

    /** 每日凌晨大批量扫尾（独立调度入口，避免单次事务过大）。 */
    public void completeOrdersAfterFlightArrivalNightSweep() {
        completeOrdersAfterFlightArrival(COMPLETE_ORDERS_NIGHT_MAX_ROUNDS, COMPLETE_ORDERS_NIGHT_BATCH);
    }

    /** 生成符合舱位布局规则的随机座位号（行 1–30，列 A–F），用于自动占座等路径。 */
    private String randomSeatNo() {
        char col = (char) ('A' + new Random().nextInt(6));
        return (new Random().nextInt(30) + 1) + String.valueOf(col);
    }

    /** 在订单对应舱位分区内，自动挑选第一个未被占用且非安全出口排的座位 */
    private String pickFirstAvailableSeatInCabin(BookingOrder order) {
        Set<String> occupied = loadOccupiedSeatNos(order.flightId);
        String orderCabin = normalizeCabinType(order.cabinType);
        int rMin;
        int rMax;
        if ("FIRST".equals(orderCabin)) {
            rMin = 1;
            rMax = 2;
        } else if ("BUSINESS".equals(orderCabin)) {
            rMin = 3;
            rMax = 5;
        } else {
            rMin = 6;
            rMax = (int) Math.ceil(DEFAULT_FLIGHT_CAPACITY / 6.0);
        }
        for (int r = rMin; r <= rMax; r++) {
            if (r == 12 || r == 21) {
                continue;
            }
            for (char c = 'A'; c <= 'F'; c++) {
                String seat = (r + String.valueOf(c)).toUpperCase(Locale.ROOT);
                if (!occupied.contains(seat)) {
                    return seat;
                }
            }
        }
        throw new BusinessException("该舱位暂无可用座位，请手动选择或稍后再试");
    }

    private BookingOrder findOrder(Long userId, Long orderId) {
        BookingOrder dbOrder = getOrder(orderId);
        if (dbOrder != null && Objects.equals(dbOrder.userId, userId)) {
            return dbOrder;
        }
        BookingOrder memOrder = orders.get(orderId);
        if (memOrder != null && Objects.equals(memOrder.userId, userId)) {
            return memOrder;
        }
        return null;
    }

    /** 先查库，异常时回退内存 holds */
    private HoldRecord findHoldById(String holdId) {
        try {
            return jdbcTemplate.queryForObject(
                "select hold_id,user_id,flight_id,seat_no,status,source_type,expire_time,order_id from t_seat_hold where hold_id = ?",
                (rs, rowNum) -> new HoldRecord(
                    rs.getString("hold_id"),
                    rs.getLong("user_id"),
                    rs.getLong("flight_id"),
                    rs.getString("seat_no"),
                    rs.getString("status"),
                    rs.getString("source_type"),
                    rs.getTimestamp("expire_time").toLocalDateTime(),
                    rs.getObject("order_id") == null ? null : rs.getLong("order_id")
                ),
                holdId
            );
        } catch (Exception ex) {
            return holds.get(holdId);
        }
    }

    /**
     * 金额：优先使用航班表应付总价（与 trip_lite.t_flight 一致），否则用请求传入，最后兜底。
     */
    private BigDecimal resolveOrderAmount(Long flightId, BigDecimal requestAmount) {
        BigDecimal fromDb = fetchFlightTicketTotal(flightId);
        if (fromDb != null && fromDb.compareTo(BigDecimal.ZERO) > 0) {
            return fromDb.setScale(2, RoundingMode.HALF_UP);
        }
        if (requestAmount != null && requestAmount.compareTo(BigDecimal.ZERO) > 0) {
            return requestAmount.setScale(2, RoundingMode.HALF_UP);
        }
        return new BigDecimal("599.00");
    }

    private BigDecimal fetchFlightTicketTotal(Long flightId) {
        try {
            return jdbcTemplate.queryForObject(
                "select base_price + fuel_fee + airport_fee from t_flight where flight_id = ? and status = 1",
                BigDecimal.class,
                flightId
            );
        } catch (Exception e) {
            return null;
        }
    }

    /** 生成订单号并插入 {@code t_flight_order}：默认经济舱，乘客 ID 列表序列化为 JSON 写入 {@code passenger_ids}。 */
    private Long insertFlightOrderOrThrow(Long userId, Long flightId, List<Long> passengerIds, String cabinType, BigDecimal amount) {
        String orderNo = "FO" + System.currentTimeMillis() + new Random().nextInt(1000);
        String passengerIdsJson = toJsonArray(passengerIds);
        String normalizedCabinType = normalizeCabinType(cabinType);
        try {
            jdbcTemplate.update(
                "insert into t_flight_order(order_no,user_id,flight_id,cabin_type,passenger_ids,total_amount,order_status,expire_time,create_time,update_time) "
                    + "values(?,?,?,?,?,?,?,?,now(),now())",
                orderNo, userId, flightId, normalizedCabinType, passengerIdsJson, amount, BookingEnums.OrderStatus.CREATED,
                LocalDateTime.now().plusMinutes(ORDER_EXPIRE_MINUTES)
            );
            return jdbcTemplate.queryForObject("select order_id from t_flight_order where order_no = ?", Long.class, orderNo);
        } catch (DuplicateKeyException e) {
            throw new BusinessException("订单号冲突，请重新下单");
        } catch (DataAccessException e) {
            throw new BusinessException("订单写入数据库失败，请检查 t_flight_order 与外键数据：" + e.getMostSpecificCause().getMessage());
        }
    }

    /** 更新机票订单状态；PAID 时同步写入 pay_time */
    private void tryUpdateOrderPayStatus(Long orderId, String status) {
        try {
            if (BookingEnums.OrderStatus.PAID.equals(status)) {
                String ticketNo = "ETK" + System.currentTimeMillis() + new Random().nextInt(1000);
                jdbcTemplate.update(
                    "update t_flight_order set order_status = ?, pay_time = now(), ticket_no = coalesce(ticket_no, ?), update_time = now() where order_id = ?",
                    status, ticketNo, orderId
                );
            } else {
                jdbcTemplate.update("update t_flight_order set order_status = ?, update_time = now() where order_id = ?",
                    status, orderId);
            }
        } catch (Exception ignored) {
            throw new BusinessException("更新订单支付状态失败：" + ignored.getMessage());
        }
    }

    /** 写入 {@code t_payment}，order_type 固定 FLIGHT */
    private void tryInsertPayment(Long orderId, String paymentNo, BigDecimal amount, String payType, String status) {
        try {
            jdbcTemplate.update(
                "insert into t_payment(pay_no,order_type,order_id,pay_amount,pay_type,pay_status,pay_time,create_time,update_time) "
                    + "values(?,?,?,?,?,?,now(),now(),now())",
                paymentNo, "FLIGHT", orderId, amount, payType, status
            );
        } catch (Exception ignored) {
            throw new BusinessException("写入支付记录失败：" + ignored.getMessage());
        }
    }

    /** 支付幂等：按 pay_no 判断是否已处理过 */
    private String findPaymentStatus(String paymentNo) {
        try {
            return jdbcTemplate.queryForObject(
                "select pay_status from t_payment where pay_no = ? limit 1",
                String.class,
                paymentNo
            );
        } catch (Exception ex) {
            return null;
        }
    }

    private void validatePassengerIds(Long userId, List<Long> passengerIds) {
        if (passengerIds == null || passengerIds.isEmpty()) {
            throw new BusinessException("请至少选择一位乘客");
        }
        for (Long passengerId : passengerIds) {
            Integer count = jdbcTemplate.queryForObject(
                "select count(1) from t_passenger where passenger_id = ? and user_id = ?",
                Integer.class,
                passengerId,
                userId
            );
            if (count == null || count == 0) {
                throw new BusinessException("包含无效乘客信息");
            }
        }
    }

    private String toJsonArray(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return "[]";
        }
        return "[" + ids.stream().map(String::valueOf).reduce((a, b) -> a + "," + b).orElse("") + "]";
    }

    private List<Long> parsePassengerIds(String passengerIdsJson) {
        if (passengerIdsJson == null || passengerIdsJson.isBlank()) {
            return List.of();
        }
        String body = passengerIdsJson.trim();
        if (!body.startsWith("[") || !body.endsWith("]")) {
            return List.of();
        }
        String raw = body.substring(1, body.length() - 1).trim();
        if (raw.isEmpty()) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        String[] parts = raw.split(",");
        for (String part : parts) {
            try {
                ids.add(Long.parseLong(part.trim().replace("\"", "")));
            } catch (Exception ignored) {
            }
        }
        return ids;
    }

    private List<Map<String, Object>> queryPassengersByIds(Long userId, List<Long> passengerIds) {
        String placeholders = String.join(",", Collections.nCopies(passengerIds.size(), "?"));
        List<Object> args = new ArrayList<>();
        args.add(userId);
        args.addAll(passengerIds);
        return jdbcTemplate.queryForList(
            "select passenger_id as passengerId, passenger_name as passengerName, cert_type as certType, cert_no as certNo, phone, gender " +
                "from t_passenger where user_id = ? and passenger_id in (" + placeholders + ") order by passenger_id asc",
            args.toArray()
        );
    }

    private String normalizeCabinType(String cabinType) {
        if (cabinType == null || cabinType.isBlank()) {
            return "ECONOMY";
        }
        String normalized = cabinType.trim().toUpperCase();
        if (!"ECONOMY".equals(normalized) && !"BUSINESS".equals(normalized) && !"FIRST".equals(normalized)) {
            return "ECONOMY";
        }
        return normalized;
    }

    private String generateGateNo(Long flightId) {
        int suffix = (int) ((flightId % 20) + 1);
        char zone = (char) ('A' + (int) (flightId % 5));
        return zone + String.valueOf(suffix);
    }

    private String generateBoardingPassUrl(Long orderId, Long passengerId, String seatNo) {
        return "https://boarding-pass.example.com/" + orderId + "/" + passengerId + "/" + seatNo;
    }

    private boolean isOrderExpired(BookingOrder order) {
        if (order.expireTime == null) {
            return false;
        }
        return LocalDateTime.now().isAfter(order.expireTime);
    }

    private void validatePayType(String payType) {
        if (payType == null) {
            throw new BusinessException("payType 不能为空");
        }
        if (!BookingEnums.PayType.WECHAT.equals(payType)
            && !BookingEnums.PayType.ALIPAY.equals(payType)
            && !BookingEnums.PayType.BANK_CARD.equals(payType)) {
            throw new BusinessException("不支持的支付方式");
        }
    }

    private void ensureFlightHasInventory(Long flightId) {
        Integer occupied = jdbcTemplate.queryForObject(
            "select count(1) from t_seat_hold where flight_id = ? and status in ('HELD','CONFIRMED')",
            Integer.class,
            flightId
        );
        int occupiedCount = occupied == null ? 0 : occupied;
        if (occupiedCount >= DEFAULT_FLIGHT_CAPACITY) {
            throw new BusinessException("余票不足");
        }
    }

    private void decrementInventoryOrThrow(Long flightId) {
        Integer occupied = jdbcTemplate.queryForObject(
            "select count(1) from t_seat_hold where flight_id = ? and status in ('HELD','CONFIRMED')",
            Integer.class,
            flightId
        );
        int occupiedCount = occupied == null ? 0 : occupied;
        if (occupiedCount >= DEFAULT_FLIGHT_CAPACITY) {
            throw new BusinessException("余票不足，无法下单");
        }
    }

    private void incrementInventory(Long flightId) {
        // 当前数据表未维护库存字段，余票通过锁座/值机记录实时计算，这里无需回写航班表。
    }

    private String normalizeReason(String reason, String fallback) {
        if (reason == null || reason.isBlank()) {
            return fallback;
        }
        String trimmed = reason.trim();
        return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
    }

    /**
     * 网上值机时间窗与 {@code t_flight.checkin_override} 一致：
     * <ul>
     *   <li>{@code AUTO}：起飞前 48 小时开放，起飞前 1 小时关闭（与 {@link CheckinWindowPolicy} 常量一致）；</li>
     *   <li>{@code FORCE_OPEN} / {@code FORCE_CLOSED}：管理员覆盖；</li>
     *   <li>{@code t_flight.status != 1}（已取消/无效）时一律不可值机；</li>
     *   <li>使用 {@link Instant} 比较，与库中 {@code datetime} 经 JDBC 转 instant 对齐。</li>
     * </ul>
     *
     * @return null 表示可值机，否则为前端可展示的拒绝原因
     */
    private String evaluateCheckinWindow(Long flightId) {
        try {
            return jdbcTemplate.queryForObject(
                "select depart_time, coalesce(checkin_override,'AUTO') as checkin_override, status "
                    + "from t_flight where flight_id = ?",
                (rs, rowNum) -> {
                    java.sql.Timestamp ts = rs.getTimestamp("depart_time");
                    Instant depart = ts == null ? null : ts.toInstant();
                    String rawOv = rs.getString("checkin_override");
                    CheckinOverride ov = CheckinOverride.fromStored(rawOv);
                    int st = rs.getInt("status");
                    boolean flightCancelled = st != 1;
                    return CheckinWindowPolicy.passengerRejectMessage(depart, ov, Instant.now(), flightCancelled);
                },
                flightId
            );
        } catch (org.springframework.dao.EmptyResultDataAccessException ex) {
            return "航班不存在或缺少起飞时间";
        } catch (Exception ex) {
            return "航班不存在或缺少起飞时间";
        }
    }

    private void ensureCheckinWindow(Long flightId) {
        String msg = evaluateCheckinWindow(flightId);
        if (msg != null) {
            throw new BusinessException(msg);
        }
    }

    /** 锁座记录（与 {@code t_seat_hold} 字段对应，用于接口返回与内存兜底） */
    public static class HoldRecord {
        public String holdId;
        public Long userId;
        public Long flightId;
        public String seatNo;
        public String status;
        public String sourceType;
        public LocalDateTime expireAt;
        public Long orderId;

        public HoldRecord(String holdId, Long userId, Long flightId, String seatNo, String status, String sourceType, LocalDateTime expireAt, Long orderId) {
            this.holdId = holdId;
            this.userId = userId;
            this.flightId = flightId;
            this.seatNo = seatNo;
            this.status = status;
            this.sourceType = sourceType;
            this.expireAt = expireAt;
            this.orderId = orderId;
        }
    }

    /**
     * 机票订单视图：兼容前端字段 id、amount、payTime 与持久化字段 orderId、totalAmount。
     */
    public static class BookingOrder {
        // 前端期望字段：id/flightId/seatNo/amount/status/createTime/payTime，同时保留 orderId/totalAmount 字段兼容旧逻辑
        public Long id;
        public Long orderId;
        public Long userId;
        public Long flightId;
        public String holdId;
        public String seatNo;
        public String status;
        public BigDecimal amount;
        public BigDecimal totalAmount;
        public LocalDateTime paidAt; // 与 payTime 含义一致
        public LocalDateTime createTime;
        public LocalDateTime payTime;
        public LocalDateTime expireTime;
        public String orderNo;
        public String ticketNo;
        public String flightNo;
        public String passengerIds;
        public String cabinType;
        /** 计划起飞时间（来自 {@code t_flight}），供前端判断值机窗口等 */
        public LocalDateTime departTime;
        /** 计划到达时间（来自 {@code t_flight}）；延误场景下可由运营更新该列作为「预计到达」参与订单完结判定 */
        public LocalDateTime arriveTime;

        public BookingOrder(Long orderId, Long userId, Long flightId, String holdId, String seatNo, String status, BigDecimal totalAmount, LocalDateTime paidAt) {
            this.orderId = orderId;
            this.userId = userId;
            this.flightId = flightId;
            this.holdId = holdId;
            this.seatNo = seatNo;
            this.status = status;
            this.totalAmount = totalAmount;
            this.paidAt = paidAt;
        }
    }

    /** 候补记录：主数据来自数据库；在 DB 不可写或异常时可能仅存在于进程内兜底结构。 */
    public static class WaitlistRecord {
        public String waitlistId;
        public Long userId;
        public Long flightId;
        public String status;
        public Integer priority;
        public LocalDateTime applyTime;
        public String promotedHoldId;
        public Long promotedOrderId;

        public WaitlistRecord(String waitlistId, Long userId, Long flightId, String status, Integer priority, LocalDateTime applyTime, String promotedHoldId, Long promotedOrderId) {
            this.waitlistId = waitlistId;
            this.userId = userId;
            this.flightId = flightId;
            this.status = status;
            this.priority = priority;
            this.applyTime = applyTime;
            this.promotedHoldId = promotedHoldId;
            this.promotedOrderId = promotedOrderId;
        }
    }
}

