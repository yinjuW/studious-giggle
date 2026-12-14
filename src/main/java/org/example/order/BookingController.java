package org.example.order;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.example.common.BusinessException;
import org.example.common.R;
import org.example.common.SessionUserIds;
import org.example.order.OrderModels.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 【本类负责】
 * 1. 锁座：单座、批量、座位图查询。
 * 2. 订单：创建、列表、详情、取消、退票。
 * 3. 支付：模拟支付完成。
 * 4. 候补：用户提交候补、我的候补列表；管理员按航班查看候补、推进下一位。
 * 5. 值机：开始值机、查询值机状态、座位图、改签座位、取消值机。
 * 6. 预选座：确认预选（与值机链路配合）。
 * 7. 定时任务：每分钟清理过期锁座（非 HTTP）。
 * 接口前缀：/api。业务在 InMemoryBookingService；用户接口需登录，两条 /api/admin/waitlists/* 需管理员角色。
 *
 * 【涉及前端】src/main/resources/flight/src/views/
 * - 用户端：Booking.vue（/booking）、Payment.vue、Checkin.vue、PreSeat.vue、Orders.vue（/center/orders）
 * - 管理端候补推进/按航班查看：admin/WaitlistManage.vue（/admin/waitlist）、Admin.vue（内嵌推进能力），对应 /api/admin/waitlists/flight/* 与 promote-next
 */
@RestController
@RequestMapping("/api")
public class BookingController {
    private final InMemoryBookingService bookingService;

    public BookingController(InMemoryBookingService bookingService) {
        this.bookingService = bookingService;
    }

    /**
     * 单座锁座：写入 {@code t_seat_hold}，来源为自主下单。
     * <p>前端：{@code POST /api/seat-holds}，JSON 体 {@link OrderModels.SeatHoldRequest}；需登录。
     */
    @PostMapping("/seat-holds")
    public R holdSeat(@RequestBody @Valid SeatHoldRequest req, HttpServletRequest request) {
        // 登录拦截器已把 userId 放入 Session，这里直接取当前下单用户
        Long userId = SessionUserIds.requireUserId(request);
        // 调用服务层锁座：flightId 必填，seatNo 可空（可空时服务层自动分配随机座位）
        final String sourceType = "SELF_ORDER";
        return R.ok(bookingService.holdSeat(userId, req.flightId(), req.seatNo(), sourceType));
    }

    /**
     * 同一航班多座批量锁座，单事务。
     * <p>前端：{@code POST /api/seat-holds/batch}，JSON 体 {@link OrderModels.SeatHoldBatchRequest}；需登录。
     */
    @PostMapping("/seat-holds/batch")
    public R holdSeatsBatch(@RequestBody @Valid SeatHoldBatchRequest req, HttpServletRequest request) {
        Long userId = SessionUserIds.requireUserId(request);
        List<InMemoryBookingService.HoldRecord> list =
            bookingService.holdSeats(userId, req.flightId(), req.seatNos(), "SELF_ORDER");
        List<Map<String, Object>> payload = new ArrayList<>(list.size());
        for (InMemoryBookingService.HoldRecord h : list) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("holdId", h.holdId);
            row.put("seatNo", h.seatNo);
            payload.add(row);
        }
        return R.ok(payload);
    }

    /**
     * 预订阶段座位图：展示某航班各舱位座位占用情况。
     * <p>前端：{@code GET /api/seat-holds/seat-map?flightId=必填&cabinType=可选}；无请求体。
     */
    @GetMapping("/seat-holds/seat-map")
    public R bookingSeatMap(@RequestParam Long flightId, @RequestParam(required = false) String cabinType) {
        return R.ok(bookingService.getSeatMapByFlight(flightId, cabinType));
    }

    /**
     * 根据占座记录创建机票订单（支持单 {@code holdId} 或多 {@code holdIds}）。
     * <p>前端：{@code POST /api/orders}，JSON 体 {@link OrderModels.CreateOrderRequest}；需登录。
     */
    @PostMapping("/orders")
    public R createOrder(@RequestBody @Valid CreateOrderRequest req, HttpServletRequest request) {
        Long userId = SessionUserIds.requireUserId(request);
        BigDecimal fallbackAmount = new BigDecimal("599.00");
        if (req.holdIds() != null && !req.holdIds().isEmpty()) {
            return R.ok(bookingService.createOrderFromHolds(userId, req.holdIds(), req.passengerIds(), req.cabinType(), fallbackAmount));
        }
        if (req.holdId() == null || req.holdId().isBlank()) {
            throw new BusinessException("请提供 holdId 或 holdIds");
        }
        return R.ok(bookingService.createOrderFromHold(userId, req.holdId(), req.passengerIds(), req.cabinType(), fallbackAmount));
    }

    /**
     * 当前用户指定订单详情。
     * <p>前端：{@code GET /api/orders/{orderId}}，路径变量 {@code orderId}；无查询参数、无请求体；需登录 Session。
     */
    @GetMapping("/orders/{orderId}")
    public R orderDetail(@PathVariable Long orderId, HttpServletRequest request) {
        Long userId = SessionUserIds.requireUserId(request);
        return R.ok(bookingService.getOrderDetailForUser(userId, orderId));
    }

    /**
     * 当前用户机票订单列表。
     * <p>前端：{@code GET /api/orders}，可选查询参数 {@code status} 过滤订单状态；无请求体；需登录。
     */
    @GetMapping("/orders")
    public R myOrders(@RequestParam(required = false) String status, HttpServletRequest request) {
        Long userId = SessionUserIds.requireUserId(request);
        return R.ok(bookingService.myOrders(userId, status));
    }

    /**
     * 用户取消待支付订单；路径 {@code orderId}；JSON 体可选 {@link OrderModels.CancelOrderRequest}（取消原因）；需登录。
     */
    @PostMapping("/orders/{orderId}/cancel")
    public R cancelOrder(@PathVariable Long orderId, @RequestBody(required = false) CancelOrderRequest req, HttpServletRequest request) {
        Long userId = SessionUserIds.requireUserId(request);
        return R.ok(bookingService.cancelOrderForUser(userId, orderId, req == null ? null : req.cancelReason()));
    }

    /**
     * 用户申请退票；JSON 体可选 {@link OrderModels.RefundOrderRequest}；需登录。
     */
    @PostMapping("/orders/{orderId}/refund")
    public R refundOrder(@PathVariable Long orderId, @RequestBody(required = false) RefundOrderRequest req, HttpServletRequest request) {
        Long userId = SessionUserIds.requireUserId(request);
        return R.ok(bookingService.refundOrderForUser(userId, orderId, req == null ? null : req.refundReason()));
    }

    /**
     * 模拟支付（非真实渠道）；JSON 体 {@link OrderModels.SimulatePayRequest}；需登录。
     */
    @PostMapping("/payments/simulate")
    public R simulatePay(@RequestBody @Valid SimulatePayRequest req, HttpServletRequest request) {
        Long userId = SessionUserIds.requireUserId(request);
        InMemoryBookingService.BookingOrder order = bookingService.pay(userId, req.orderId(), req.paymentNo(), req.payType(), req.success());
        boolean paid = BookingEnums.OrderStatus.PAID.equals(order.status);
        if (paid) {
            return R.ok()
                .put("paymentNo", req.paymentNo())
                .put("order", order)
                .put("msg", "支付成功");
        }
        return R.error(1, "支付失败")
            .put("paymentNo", req.paymentNo())
            .put("order", order);
    }

    /**
     * 航班候补入队；JSON 体 {@link OrderModels.WaitlistRequest}；需登录。
     */
    @PostMapping("/waitlists")
    public R joinWaitlist(@RequestBody @Valid WaitlistRequest req, HttpServletRequest request) {
        Long userId = SessionUserIds.requireUserId(request);
        return R.ok(bookingService.joinWaitlist(userId, req.flightId(), req.priority()));
    }

    /**
     * 当前用户候补申请列表。
     * <p>前端：{@code GET /api/waitlists/me}，无查询参数、无请求体；需登录。
     */
    @GetMapping("/waitlists/me")
    public R myWaitlist(HttpServletRequest request) {
        Long userId = SessionUserIds.requireUserId(request);
        return R.ok(bookingService.myWaitlist(userId));
    }

    /**
     * 管理员将下一顺位候补晋升为占座+待支付订单。
     * <p>前端：{@code POST /api/admin/waitlists/promote-next?flightId=}，仅查询参数、无 JSON 体；需管理员 Session。
     */
    @PostMapping("/admin/waitlists/promote-next")
    public R promoteNext(@RequestParam Long flightId, HttpServletRequest request) {
        String role = String.valueOf(request.getSession().getAttribute("role"));
        if (!"ADMIN".equalsIgnoreCase(role)) {
            throw new BusinessException("仅管理员可执行候补晋升");
        }
        return R.ok(bookingService.promoteNextWaitlist(flightId));
    }

    /**
     * 管理员查看某航班候补队列。
     * <p>前端：{@code GET /api/admin/waitlists/flight/{flightId}}，路径变量 {@code flightId}；无请求体；需管理员 Session。
     */
    @GetMapping("/admin/waitlists/flight/{flightId}")
    public R waitlistByFlight(@PathVariable Long flightId, HttpServletRequest request) {
        String role = String.valueOf(request.getSession().getAttribute("role"));
        if (!"ADMIN".equalsIgnoreCase(role)) {
            throw new BusinessException("仅管理员可查看候补队列");
        }
        return R.ok(bookingService.listWaitlistByFlight(flightId));
    }

    /**
     * 已支付订单换座；JSON 体 {@link OrderModels.ChangeSeatRequest}；需登录。
     */
    @PostMapping("/checkins/{orderId}/change-seats")
    public R changeSeat(@PathVariable Long orderId, @RequestBody @Valid ChangeSeatRequest req, HttpServletRequest request) {
        Long userId = SessionUserIds.requireUserId(request);
        return R.ok().put("newSeatNo", bookingService.changeSeat(userId, orderId, req.passengerId(), req.newSeatNo()));
    }

    /**
     * 开始值机；JSON 体 {@link OrderModels.CheckinStartRequest}；需登录。
     */
    @PostMapping("/checkins/start")
    public R startCheckin(@RequestBody @Valid CheckinStartRequest req, HttpServletRequest request) {
        Long userId = SessionUserIds.requireUserId(request);
        return R.ok(bookingService.startCheckin(userId, req.orderId(), req.passengerId(), req.seatNo()));
    }

    /**
     * 取消值机；JSON 体 {@link OrderModels.CheckinCancelRequest}；需登录。
     */
    @PostMapping("/checkins/{orderId}/cancel")
    public R cancelCheckin(@PathVariable Long orderId, @RequestBody @Valid CheckinCancelRequest req, HttpServletRequest request) {
        Long userId = SessionUserIds.requireUserId(request);
        return R.ok(bookingService.cancelCheckin(userId, orderId, req.passengerId()));
    }

    /**
     * 查询某订单下值机记录列表。
     * <p>前端：{@code GET /api/checkins/{orderId}}，路径变量 {@code orderId}；无请求体；需登录且订单属本人。
     */
    @GetMapping("/checkins/{orderId}")
    public R getCheckin(@PathVariable Long orderId, HttpServletRequest request) {
        Long userId = SessionUserIds.requireUserId(request);
        return R.ok(bookingService.getCheckinByOrder(userId, orderId));
    }

    /**
     * 值机/换座场景下的航班座位图。
     * <p>前端：{@code GET /api/checkins/{orderId}/seat-map}，可选查询参数 {@code passengerId}；无请求体；需登录。
     */
    @GetMapping("/checkins/{orderId}/seat-map")
    public R seatMap(
            @PathVariable Long orderId,
            @RequestParam(required = false) Long passengerId,
            HttpServletRequest request
    ) {
        Long userId = SessionUserIds.requireUserId(request);
        return R.ok(bookingService.getSeatMapByOrder(userId, orderId, passengerId));
    }

    /**
     * 预选座位（值机前）；JSON 体 {@link OrderModels.PreSeatRequest}；需登录。
     */
    @PostMapping("/pre-seat/confirm")
    public R preSeatConfirm(@RequestBody @Valid PreSeatRequest req, HttpServletRequest request) {
        Long userId = SessionUserIds.requireUserId(request);
        return R.ok(bookingService.preSelectSeat(userId, req.orderId(), req.seatNo()));
    }

    /** 定时任务：每 60 秒释放过期锁座；并分批将「航班计划到达已过」的订单置为 COMPLETED（短事务，多轮上限见服务层常量）。 */
    @Scheduled(fixedDelay = 60000L)
    public void releaseExpiredHoldTask() {
        bookingService.releaseExpiredHolds();
        bookingService.completeOrdersAfterFlightArrival();
    }

    /**
     * 每日凌晨 2:00（服务器默认时区）大批量扫尾完结订单，与分钟级任务互补；单轮仍限制行数，避免单次事务过大。
     */
    @Scheduled(cron = "0 0 2 * * ?")
    public void completeOrdersAfterFlightNightTask() {
        bookingService.completeOrdersAfterFlightArrivalNightSweep();
    }
}
