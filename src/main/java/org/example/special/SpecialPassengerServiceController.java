package org.example.special;

import jakarta.servlet.http.HttpServletRequest;
import org.example.common.R;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 【本类负责】
 * 1. 可申请服务的已支付机票订单、申请页下拉选项。
 * 2. 提交申请、我的申请列表与筛选、单条详情、审核前修改申请（PUT）。
 * 接口前缀：/api/special-passenger-services。业务在 UserSpecialPassengerService；均需登录。
 *
 * 【涉及前端】src/main/resources/flight/src/views/SpecialPassengerHome.vue、SpecialPassengerApply.vue、
 * MySpecialPassengerServices.vue（/special-passenger*、/center/special-passenger）
 */
@RestController
@RequestMapping("/api/special-passenger-services")
public class SpecialPassengerServiceController {
    private final UserSpecialPassengerService userSpecialPassengerService;

    public SpecialPassengerServiceController(UserSpecialPassengerService userSpecialPassengerService) {
        this.userSpecialPassengerService = userSpecialPassengerService;
    }

    /**
     * 可申请特殊旅客服务的已支付机票订单列表。
     * <p>前端：{@code GET /api/special-passenger-services/eligible-orders}，无参数、无请求体；需登录。
     */
    @GetMapping("/eligible-orders")
    public R eligibleOrders(HttpServletRequest request) {
        return userSpecialPassengerService.listEligibleOrders(request);
    }

    /**
     * 申请页下拉选项（服务类型等），与订单联动。
     * <p>前端：{@code GET /api/special-passenger-services/order-options}，无参数、无请求体；需登录。
     */
    @GetMapping("/order-options")
    public R orderOptions(HttpServletRequest request) {
        return userSpecialPassengerService.listOrderOptions(request);
    }

    /**
     * 当前用户特殊旅客服务申请列表。
     * <p>前端：{@code GET /api/special-passenger-services?serviceType=&status=&keyword=}，均可选；无请求体；需登录。
     */
    @GetMapping
    public R myList(HttpServletRequest request,
                    @RequestParam(required = false) String serviceType,
                    @RequestParam(required = false) String status,
                    @RequestParam(required = false) String keyword) {
        return userSpecialPassengerService.listMyApplications(request, serviceType, status, keyword);
    }

    /**
     * 单条申请详情。
     * <p>前端：{@code GET /api/special-passenger-services/{serviceId}}，路径变量；无请求体；需登录。
     */
    @GetMapping("/{serviceId}")
    public R myDetail(@PathVariable long serviceId, HttpServletRequest request) {
        return userSpecialPassengerService.getMyDetail(serviceId, request);
    }

    /** 新建特殊旅客服务申请；{@code POST} JSON；需登录。 */
    @PostMapping
    public R create(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        return userSpecialPassengerService.createApplication(body, request);
    }

    /** 更新草稿或审核前申请；路径变量 {@code serviceId}；{@code body} 为 JSON；需登录。 */
    @PutMapping("/{serviceId}")
    public R update(@PathVariable long serviceId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return userSpecialPassengerService.updateApplication(serviceId, body, request);
    }
}
