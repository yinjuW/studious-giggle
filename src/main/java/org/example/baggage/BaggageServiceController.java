package org.example.baggage;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.example.common.R;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 【本类负责】
 * 1. 上架行李加购套餐列表。
 * 2. 当前用户已申请记录。
 * 3. 提交加购申请（JSON）。
 * 接口前缀：/api/baggage-services。业务在 UserBaggageService；写操作需登录。
 *
 * 【涉及前端】src/main/resources/flight/src/views/ExtraBaggage.vue，路由 /extra-baggage
 */
@RestController
@RequestMapping("/api/baggage-services")
public class BaggageServiceController {
    private final UserBaggageService userBaggageService;

    public BaggageServiceController(UserBaggageService userBaggageService) {
        this.userBaggageService = userBaggageService;
    }

    /**
     * 上架行李加购套餐列表（用户选购前展示）。
     * <p>前端：{@code GET /api/baggage-services/packages}，无查询参数、无请求体。
     */
    @GetMapping("/packages")
    public R packages() {
        return userBaggageService.listPackages();
    }

    /**
     * 当前用户已申请的行李服务记录。
     * <p>前端：{@code GET /api/baggage-services/me}，无查询参数、无请求体；需登录 Session。
     */
    @GetMapping("/me")
    public R myServices(HttpServletRequest request) {
        return userBaggageService.listMyApplications(request);
    }

    /** 提交行李加购申请；前端：{@code POST /api/baggage-services}，{@code body} 为 JSON；需登录。 */
    @PostMapping
    public R apply(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        return userBaggageService.apply(body, request);
    }

    /** 行李服务支付：仅 {@code APPLIED} 可付；成功则 {@code service_status=PAID} 并写 {@code t_payment}（{@code order_type=BAGGAGE}）。 */
    @PostMapping("/pay")
    public R pay(@RequestBody @Valid BaggageSimulatePayRequest req, HttpServletRequest request) {
        return userBaggageService.simulatePay(req, request);
    }
}
