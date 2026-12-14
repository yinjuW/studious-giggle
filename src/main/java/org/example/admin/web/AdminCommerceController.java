package org.example.admin.web;

import jakarta.servlet.http.HttpServletRequest;
import org.example.admin.commerce.AdminCommerceService;
import org.example.admin.commerce.dto.BaggageServiceCreateRequest;
import org.example.admin.commerce.dto.BaggageServiceUpdateRequest;
import org.example.admin.commerce.dto.FlightOrderStatusPatchRequest;
import org.example.admin.commerce.dto.PassengerUpdateRequest;
import org.example.admin.commerce.dto.SpecialPassengerAuditRequest;
import org.example.admin.commerce.dto.SpecialPassengerServiceCreateRequest;
import org.example.admin.commerce.dto.SpecialPassengerServiceUpdateRequest;
import org.example.admin.dto.HotelStatusPatchRequest;
import org.example.admin.dto.HotelUpsertRequest;
import org.example.common.BusinessException;
import org.example.common.R;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 【本类负责】
 * 1. 机票订单：列表、导出、详情、全量详情、改状态、取消、退票（双路径 /orders 与 /flight-orders）。
 * 2. 酒店主数据：列表与详情（写操作在代码中冻结为只读抛异常）。
 * 3. 酒店订单、套餐订单：接口保留但业务下线直接抛异常。
 * 4. 支付流水：列表、详情、重试。
 * 5. 乘机人档案：列表、详情、改、删（管理端跨用户查）。
 * 6. 行李加购服务单：列表、增改删、退款。
 * 7. 特殊旅客服务申请：列表、增改、审核。
 * 8. 值机记录：列表、详情、取消值机。
 * 9. 锁座记录：列表、释放锁座。
 * 10. 候补：列表、取消候补。
 * 接口前缀：/api/admin。业务在 AdminCommerceService；部分 GET 导出为 Excel 流。
 *
 * 【涉及前端】均在 src/main/resources/flight/src/views/admin/ 下：
 * OrderManage.vue、OrderDetail.vue（/admin/orders*），HotelManage.vue，HotelOrderManage.vue，PackageOrderManage.vue，
 * PaymentManage.vue，PassengerManage.vue，BaggageManage.vue，SpecialPassengerServiceManage.vue，
 * CheckinManage.vue，SeatHoldManage.vue，WaitlistManage.vue（路由 /admin/waitlist）
 */
@RestController
@RequestMapping("/api/admin")
public class AdminCommerceController {
    private final AdminCommerceService commerceService;

    public AdminCommerceController(AdminCommerceService commerceService) {
        this.commerceService = commerceService;
    }

    // ---------- 机票订单，OrderManage.vue / OrderDetail.vue ----------

    /** 机票订单分页。GET /flight-orders 与 /orders 等价。页面：OrderManage.vue */
    @GetMapping({"/flight-orders", "/orders"})
    public R orderList(HttpServletRequest request,
                       @RequestParam(required = false) Long userId,
                       @RequestParam(required = false) Long flightId,
                       @RequestParam(required = false) String status,
                       @RequestParam(required = false) String startDate,
                       @RequestParam(required = false) String endDate,
                       @RequestParam(required = false) Integer page,
                       @RequestParam(required = false) Integer size) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(commerceService.listFlightOrdersPaged(userId, flightId, status, startDate, endDate, page, size));
    }

    /** 订单导出 Excel。GET .../export。页面：OrderManage.vue */
    @GetMapping({"/flight-orders/export", "/orders/export"})
    public ResponseEntity<byte[]> exportOrders(HttpServletRequest request,
                                               @RequestParam(required = false) Long userId,
                                               @RequestParam(required = false) Long flightId,
                                               @RequestParam(required = false) String status,
                                               @RequestParam(required = false) String startDate,
                                               @RequestParam(required = false) String endDate) {
        AdminAuthSupport.assertAdmin(request);
        List<Map<String, Object>> rows = commerceService.listFlightOrders(userId, flightId, status, startDate, endDate);
        return AdminWebUtils.excelResponse(
            "flight-order-list.xlsx",
            AdminWebUtils.buildWorkbook("机票订单列表", new String[]{"订单ID", "订单号", "用户", "航班号", "金额", "状态", "创建时间", "计划到达"}, rows, row -> new Object[]{
                row.get("id"),
                row.get("orderNo"),
                row.get("username"),
                row.get("flightNo"),
                row.get("price"),
                row.get("status"),
                row.get("createTime"),
                row.get("arriveTime")
            })
        );
    }

    /** 订单详情。GET .../{orderId}。页面：OrderManage.vue、OrderDetail.vue */
    @GetMapping({"/flight-orders/{orderId}", "/orders/{orderId}"})
    public R flightOrderDetail(HttpServletRequest request, @PathVariable long orderId) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(commerceService.getFlightOrder(orderId));
    }

    /** 订单聚合详情（乘客、支付等）。GET /orders/{id}/full-detail。页面：OrderDetail.vue */
    @GetMapping("/orders/{orderId}/full-detail")
    public R flightOrderFullDetail(HttpServletRequest request, @PathVariable long orderId) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(commerceService.getFlightOrderFullDetail(orderId));
    }

    /** 退票。POST .../refund。页面：OrderManage.vue、OrderDetail.vue */
    @PostMapping({"/flight-orders/{orderId}/refund", "/orders/{orderId}/refund"})
    public R refundOrder(HttpServletRequest request, @PathVariable long orderId) {
        AdminAuthSupport.assertAdmin(request);
        commerceService.refundFlightOrder(orderId);
        return R.ok().put("orderId", orderId);
    }

    /** 改订单状态。PUT .../status。页面：OrderManage.vue、OrderDetail.vue */
    @PutMapping({"/flight-orders/{orderId}/status", "/orders/{orderId}/status"})
    public R updateFlightOrderStatus(HttpServletRequest request, @PathVariable long orderId, @RequestBody FlightOrderStatusPatchRequest body) {
        AdminAuthSupport.assertAdmin(request);
        if (body == null || body.status() == null || body.status().isBlank()) {
            throw new BusinessException("请求体需包含 status 字段");
        }
        commerceService.adminSetFlightOrderStatus(orderId, body.status());
        return R.ok().put("orderId", orderId);
    }

    /** 取消订单。POST .../cancel。页面：OrderManage.vue、OrderDetail.vue */
    @PostMapping({"/flight-orders/{orderId}/cancel", "/orders/{orderId}/cancel"})
    public R cancelOrder(HttpServletRequest request, @PathVariable long orderId) {
        AdminAuthSupport.assertAdmin(request);
        commerceService.cancelFlightOrder(orderId);
        return R.ok().put("orderId", orderId);
    }

    // ---------- 酒店主数据，HotelManage.vue（写接口当前冻结） ----------

    /** 酒店分页。GET /hotels。页面：HotelManage.vue */
    @GetMapping("/hotels")
    public R hotelList(HttpServletRequest request,
                       @RequestParam(required = false) String hotelName,
                       @RequestParam(required = false) Long cityId,
                       @RequestParam(required = false) String city,
                       @RequestParam(required = false) Integer starLevel,
                       @RequestParam(required = false) Integer page,
                       @RequestParam(required = false) Integer size) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(commerceService.listHotelsPaged(hotelName, cityId, city, starLevel, page, size));
    }

    /** 酒店详情。GET /hotels/{id}。页面：HotelManage.vue */
    @GetMapping("/hotels/{hotelId}")
    public R hotelDetail(HttpServletRequest request, @PathVariable long hotelId) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(commerceService.getHotel(hotelId));
    }

    /** 以下酒店写接口在代码里固定抛「只读冻结」，前端若仍调用会得到业务异常。页面：HotelManage.vue */
    @PostMapping("/hotels")
    public R createHotel(HttpServletRequest request, @RequestBody HotelUpsertRequest body) {
        AdminAuthSupport.assertAdmin(request);
        throw new BusinessException("酒店数据已冻结为只读展示，不允许新增");
    }

    @PutMapping("/hotels/{hotelId}")
    public R updateHotel(HttpServletRequest request, @PathVariable long hotelId, @RequestBody HotelUpsertRequest body) {
        AdminAuthSupport.assertAdmin(request);
        throw new BusinessException("酒店数据已冻结为只读展示，不允许更新");
    }

    @DeleteMapping("/hotels/{hotelId}")
    public R deleteHotel(HttpServletRequest request, @PathVariable long hotelId) {
        AdminAuthSupport.assertAdmin(request);
        throw new BusinessException("酒店数据已冻结为只读展示，不允许删除");
    }

    @PatchMapping("/hotels/{hotelId}/status")
    public R patchHotelStatus(HttpServletRequest request, @PathVariable long hotelId, @RequestBody HotelStatusPatchRequest body) {
        AdminAuthSupport.assertAdmin(request);
        throw new BusinessException("酒店数据已冻结为只读展示，不允许变更状态");
    }

    // ---------- 酒店订单（业务已下线），HotelOrderManage.vue ----------

    @GetMapping("/hotel-orders")
    public R hotelOrderList(HttpServletRequest request,
                            @RequestParam(required = false) Long userId,
                            @RequestParam(required = false) Long hotelId,
                            @RequestParam(required = false) String status) {
        AdminAuthSupport.assertAdmin(request);
        throw new BusinessException("酒店业务模块已下线，不提供酒店订单接口");
    }

    @GetMapping("/hotel-orders/{orderId}")
    public R hotelOrderDetail(HttpServletRequest request, @PathVariable long orderId) {
        AdminAuthSupport.assertAdmin(request);
        throw new BusinessException("酒店业务模块已下线，不提供酒店订单接口");
    }

    @PostMapping("/hotel-orders/{orderId}/cancel")
    public R cancelHotelOrder(HttpServletRequest request, @PathVariable long orderId) {
        AdminAuthSupport.assertAdmin(request);
        throw new BusinessException("酒店业务模块已下线，不提供酒店订单接口");
    }

    @PostMapping("/hotel-orders/{orderId}/refund")
    public R refundHotelOrder(HttpServletRequest request, @PathVariable long orderId) {
        AdminAuthSupport.assertAdmin(request);
        throw new BusinessException("酒店业务模块已下线，不提供酒店订单接口");
    }

    // ---------- 套餐订单（业务已下线），PackageOrderManage.vue ----------

    @GetMapping("/package-orders")
    public R packageOrderList(HttpServletRequest request,
                              @RequestParam(required = false) Long userId,
                              @RequestParam(required = false) String status) {
        AdminAuthSupport.assertAdmin(request);
        throw new BusinessException("机酒套餐业务已下线，不提供套餐订单接口");
    }

    @GetMapping("/package-orders/{packageId}")
    public R packageOrderDetail(HttpServletRequest request, @PathVariable long packageId) {
        AdminAuthSupport.assertAdmin(request);
        throw new BusinessException("机酒套餐业务已下线，不提供套餐订单接口");
    }

    @PostMapping("/package-orders/{packageId}/cancel")
    public R cancelPackageOrder(HttpServletRequest request, @PathVariable long packageId) {
        AdminAuthSupport.assertAdmin(request);
        throw new BusinessException("机酒套餐业务已下线，不提供套餐订单接口");
    }

    // ---------- 支付，PaymentManage.vue ----------

    /** 支付分页。GET /payments。页面：PaymentManage.vue */
    @GetMapping("/payments")
    public R paymentList(HttpServletRequest request,
                         @RequestParam(required = false) String payNo,
                         @RequestParam(required = false) String orderType,
                         @RequestParam(required = false) String payStatus,
                         @RequestParam(required = false) String recordDateStart,
                         @RequestParam(required = false) String recordDateEnd,
                         @RequestParam(required = false) Integer page,
                         @RequestParam(required = false) Integer size) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(commerceService.listPaymentsPaged(payNo, orderType, payStatus, recordDateStart, recordDateEnd, page, size));
    }

    /** 支付详情。GET /payments/{payId}。页面：PaymentManage.vue */
    @GetMapping("/payments/{payId}")
    public R paymentDetail(HttpServletRequest request, @PathVariable long payId) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(commerceService.getPayment(payId));
    }

    /** 支付重试。POST /payments/{payId}/retry。页面：PaymentManage.vue */
    @PostMapping("/payments/{payId}/retry")
    public R retryPayment(HttpServletRequest request, @PathVariable long payId) {
        AdminAuthSupport.assertAdmin(request);
        commerceService.retryPayment(payId);
        return R.ok().put("payId", payId);
    }

    // ---------- 乘客（乘机人档案），PassengerManage.vue ----------

    /** 乘客分页。GET /passengers。页面：PassengerManage.vue */
    @GetMapping("/passengers")
    public R passengerList(HttpServletRequest request,
                           @RequestParam(required = false) Long userId,
                           @RequestParam(required = false) String passengerName,
                           @RequestParam(required = false) String idNo,
                           @RequestParam(required = false) Integer page,
                           @RequestParam(required = false) Integer size) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(commerceService.listPassengersPaged(userId, passengerName, idNo, page, size));
    }

    /** 乘客详情。GET /passengers/{id}。页面：PassengerManage.vue */
    @GetMapping("/passengers/{passengerId}")
    public R passengerDetail(HttpServletRequest request, @PathVariable long passengerId) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(commerceService.getPassenger(passengerId));
    }

    /** 改乘客。PUT。页面：PassengerManage.vue */
    @PutMapping("/passengers/{passengerId}")
    public R updatePassenger(HttpServletRequest request, @PathVariable long passengerId, @RequestBody PassengerUpdateRequest body) {
        AdminAuthSupport.assertAdmin(request);
        commerceService.updatePassenger(passengerId, body);
        return R.ok();
    }

    /** 删乘客。DELETE。页面：PassengerManage.vue */
    @DeleteMapping("/passengers/{passengerId}")
    public R deletePassenger(HttpServletRequest request, @PathVariable long passengerId) {
        AdminAuthSupport.assertAdmin(request);
        commerceService.deletePassenger(passengerId);
        return R.ok();
    }

    // ---------- 行李加购，BaggageManage.vue ----------

    /** 行李服务单分页。GET /baggage-services。页面：BaggageManage.vue */
    @GetMapping("/baggage-services")
    public R baggageServices(HttpServletRequest request,
                             @RequestParam(required = false) Long userId,
                             @RequestParam(required = false) Long orderId,
                             @RequestParam(required = false) String status,
                             @RequestParam(required = false) Boolean oversized,
                             @RequestParam(required = false) Integer page,
                             @RequestParam(required = false) Integer size) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(commerceService.listBaggageServicesPaged(userId, orderId, status, oversized, page, size));
    }

    @PostMapping("/baggage-services")
    public R createBaggageService(HttpServletRequest request, @RequestBody BaggageServiceCreateRequest body) {
        AdminAuthSupport.assertAdmin(request);
        long id = commerceService.createBaggageService(body);
        return R.ok().put("id", id);
    }

    @PutMapping("/baggage-services/{baggageId}")
    public R updateBaggageService(HttpServletRequest request, @PathVariable long baggageId, @RequestBody BaggageServiceUpdateRequest body) {
        AdminAuthSupport.assertAdmin(request);
        commerceService.updateBaggageService(baggageId, body);
        return R.ok();
    }

    @PostMapping("/baggage-services/{baggageId}/refund")
    public R refundBaggageService(HttpServletRequest request, @PathVariable long baggageId) {
        AdminAuthSupport.assertAdmin(request);
        commerceService.refundBaggageService(baggageId);
        return R.ok().put("baggageId", baggageId);
    }

    @DeleteMapping("/baggage-services/{baggageId}")
    public R deleteBaggageService(HttpServletRequest request, @PathVariable long baggageId) {
        AdminAuthSupport.assertAdmin(request);
        commerceService.deleteBaggageService(baggageId);
        return R.ok();
    }

    // ---------- 特殊旅客服务，SpecialPassengerServiceManage.vue ----------

    /** 申请单分页。GET /special-passenger-services。页面：SpecialPassengerServiceManage.vue */
    @GetMapping("/special-passenger-services")
    public R specialPassengerServices(HttpServletRequest request,
                                      @RequestParam(required = false) String serviceType,
                                      @RequestParam(required = false) String status,
                                      @RequestParam(required = false) String keyword,
                                      @RequestParam(required = false) Integer page,
                                      @RequestParam(required = false) Integer size) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(commerceService.listSpecialPassengerServicesPaged(serviceType, status, keyword, page, size));
    }

    @PostMapping("/special-passenger-services")
    public R createSpecialPassengerService(HttpServletRequest request, @RequestBody SpecialPassengerServiceCreateRequest body) {
        AdminAuthSupport.assertAdmin(request);
        long id = commerceService.createSpecialPassengerService(body);
        return R.ok().put("id", id);
    }

    @PutMapping("/special-passenger-services/{serviceId}")
    public R updateSpecialPassengerService(HttpServletRequest request, @PathVariable long serviceId, @RequestBody SpecialPassengerServiceUpdateRequest body) {
        AdminAuthSupport.assertAdmin(request);
        commerceService.updateSpecialPassengerService(serviceId, body);
        return R.ok();
    }

    /** 审核。POST .../audit。页面：SpecialPassengerServiceManage.vue */
    @PostMapping("/special-passenger-services/{serviceId}/audit")
    public R auditSpecialPassengerService(HttpServletRequest request, @PathVariable long serviceId, @RequestBody SpecialPassengerAuditRequest body) {
        AdminAuthSupport.assertAdmin(request);
        String status = AdminWebUtils.str(body.status());
        String opinion = AdminWebUtils.str(body.auditOpinion());
        String username = String.valueOf(request.getSession().getAttribute("username"));
        commerceService.auditSpecialPassengerService(serviceId, status, opinion, username);
        return R.ok();
    }

    // ---------- 值机，CheckinManage.vue ----------

    /** 值机记录分页。GET /checkins。页面：CheckinManage.vue */
    @GetMapping("/checkins")
    public R checkinList(HttpServletRequest request,
                         @RequestParam(required = false) Long orderId,
                         @RequestParam(required = false) String passengerName,
                         @RequestParam(required = false) String seatNo,
                         @RequestParam(required = false) String status,
                         @RequestParam(required = false) Integer page,
                         @RequestParam(required = false) Integer size) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(commerceService.listCheckinsPaged(orderId, passengerName, seatNo, status, page, size));
    }

    /** 值机详情。GET /checkins/{id}。页面：CheckinManage.vue */
    @GetMapping("/checkins/{checkinId}")
    public R checkinDetail(HttpServletRequest request, @PathVariable long checkinId) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(commerceService.getCheckin(checkinId));
    }

    /** 取消值机。POST .../cancel。页面：CheckinManage.vue */
    @PostMapping("/checkins/{checkinId}/cancel")
    public R cancelCheckin(HttpServletRequest request, @PathVariable long checkinId) {
        AdminAuthSupport.assertAdmin(request);
        commerceService.cancelCheckin(checkinId);
        return R.ok().put("checkinId", checkinId);
    }

    // ---------- 锁座，SeatHoldManage.vue ----------

    /** 锁座分页。GET /seat-holds。页面：SeatHoldManage.vue */
    @GetMapping("/seat-holds")
    public R seatHoldList(HttpServletRequest request,
                          @RequestParam(required = false) Long flightId,
                          @RequestParam(required = false) String seatNo,
                          @RequestParam(required = false) String status,
                          @RequestParam(required = false) Integer page,
                          @RequestParam(required = false) Integer size) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(commerceService.listSeatHoldsPaged(flightId, seatNo, status, page, size));
    }

    /** 释放锁座。POST /seat-holds/{holdId}/release。页面：SeatHoldManage.vue */
    @PostMapping("/seat-holds/{holdId}/release")
    public R releaseSeatHold(HttpServletRequest request, @PathVariable String holdId) {
        AdminAuthSupport.assertAdmin(request);
        commerceService.releaseSeatHold(holdId);
        return R.ok().put("holdId", holdId);
    }

    // ---------- 候补，WaitlistManage.vue（路由 waitlist） ----------

    /** 候补分页。GET /waitlists。页面：WaitlistManage.vue */
    @GetMapping("/waitlists")
    public R waitlistList(HttpServletRequest request,
                          @RequestParam(required = false) String flightId,
                          @RequestParam(required = false) String userId,
                          @RequestParam(required = false) String status,
                          @RequestParam(required = false) Integer page,
                          @RequestParam(required = false) Integer size) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(commerceService.listWaitlistsPaged(
            AdminWebUtils.parseOptionalLong(flightId),
            AdminWebUtils.parseOptionalLong(userId),
            status,
            page,
            size
        ));
    }

    /** 取消候补。POST /waitlists/{id}/cancel。页面：WaitlistManage.vue */
    @PostMapping("/waitlists/{waitlistId}/cancel")
    public R cancelWaitlist(HttpServletRequest request, @PathVariable long waitlistId) {
        AdminAuthSupport.assertAdmin(request);
        commerceService.cancelWaitlist(waitlistId);
        return R.ok().put("waitlistId", waitlistId);
    }
}
