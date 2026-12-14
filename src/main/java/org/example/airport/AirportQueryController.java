package org.example.airport;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.example.common.R;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 【本类负责】
 * 1. 按城市列出启用机场（cityId 非法时返回空列表，避免绑定异常打断前端）。
 * 2. 机场远程搜索、按 ID 取单条等查询能力（见各方法路径）。
 * 接口前缀：/api/airports，GET、免登录。业务在 AirportQueryService。
 *
 * 【涉及前端】src/main/resources/flight/src/views/FlightSearch.vue、Booking.vue 等需要机场下拉的页面。
 */
@RestController
@RequestMapping("/api/airports")
public class AirportQueryController {
    private final AirportQueryService airportQueryService;

    public AirportQueryController(AirportQueryService airportQueryService) {
        this.airportQueryService = airportQueryService;
    }

    /**
     * 按城市列出启用机场。
     * {@code cityId} 使用字符串接收，避免 query 中出现空串/非法值时 Spring 绑定 {@code long} 直接 400/500，
     * 非法时返回空列表（前端显示「无数据」而不抛全局异常）。
     *
     * @param cityId 城市 ID，必填且为数字
     */
    @GetMapping
    public R listByCity(@RequestParam(required = false) String cityId) {
        if (cityId == null || cityId.isBlank()) {
            return R.ok(Collections.emptyList());
        }
        try {
            long id = Long.parseLong(cityId.trim());
            if (id <= 0) {
                return R.ok(Collections.emptyList());
            }
            List<Map<String, Object>> rows = airportQueryService.listByCityId(id);
            return R.ok(rows);
        } catch (NumberFormatException ex) {
            return R.ok(Collections.emptyList());
        }
    }

    /**
     * 关键字模糊搜索机场（名称 / IATA / 城市名）。
     * @param q     关键字，可空
     * @param limit 条数上限，默认 40，最大 80
     */
    @GetMapping("/search")
    public R search(@RequestParam(required = false) String q, @RequestParam(required = false) Integer limit) {
        int lim = limit == null ? 40 : limit;
        return R.ok(airportQueryService.search(q, lim));
    }

    /**
     * 按 ID 查询单条启用机场（路径使用 {@code /one}，避免与数字路径段混淆）。
     */
    @GetMapping("/one")
    public R one(@RequestParam long id) {
        Map<String, Object> row = airportQueryService.getById(id);
        if (row == null) {
            return R.error("机场不存在或已停用");
        }
        return R.ok(row);
    }
}
