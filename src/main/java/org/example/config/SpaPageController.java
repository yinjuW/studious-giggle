package org.example.config;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 【本类负责】
 * 1. 将站点内用户端与管理端前端路由路径统一 forward 到 index.html，避免 history 模式刷新 404。
 * 2. favicon 请求返回 204，避免缺资源报错。
 * 非 JSON API：浏览器 GET 地址栏或刷新触发，由 Vue Router 再解析；静态资源来自 classpath:/flight/dist/。
 *
 * 【涉及前端】与 src/main/resources/flight/src/router/index.js 中 path 列表保持一致（含 /admin/**）。
 */
@Controller
public class SpaPageController {

    /** 浏览器请求站点图标；无请求体，返回 204 避免静态资源缺失异常。 */
    @GetMapping("/favicon.ico")
    public ResponseEntity<Void> favicon() {
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    /** Vue SPA 入口：匹配前端路由路径，转发 index.html；无查询参数、无 API 请求体。 */
    @GetMapping({
        "/",
        "/login",
        "/register",
        "/reset-password",
        "/home",
        "/home/**",
        "/flights",
        "/flights/**",
        "/strategies",
        "/strategies/**",
        "/strategy",
        "/strategy/**",
        "/booking",
        "/payment",
        "/checkin",
        "/pre-seat",
        "/extra-baggage",
        "/special-passenger",
        "/special-passenger/**",
        "/flight-status",
        "/refund-change",
        "/travel-tips",
        "/map",
        "/notices",
        "/notices/**",
        "/center",
        "/center/**",
        "/my-orders",
        "/orders",
        "/passengers",
        "/profile",
        "/collections",
        "/user/messages",
        "/admin",
        "/admin/**"
    })
    public String spaEntry() {
        return "forward:/index.html";
    }
}
