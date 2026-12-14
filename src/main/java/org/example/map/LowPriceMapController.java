package org.example.map;

import jakarta.servlet.http.HttpServletRequest;
import org.example.common.R;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 【本类负责】
 * 1. 地图可用城市点位、按 IP 或参数推断默认出发地。
 * 2. 目的地低价、城市图库等与特价地图相关的只读数据。
 * 接口前缀：/api/map，GET、免登录为主。业务在 LowPriceMapService；部分接口读请求 IP。
 *
 * 【涉及前端】src/main/resources/flight/src/views/Map.vue，路由 /map
 */
@RestController
@RequestMapping("/api/map")
public class LowPriceMapController {

    private final LowPriceMapService lowPriceMapService;

    public LowPriceMapController(LowPriceMapService lowPriceMapService) {
        this.lowPriceMapService = lowPriceMapService;
    }

    /**
     * 地图可用的城市点位列表（坐标、是否具备机场等）。
     * <p>前端：{@code GET /api/map/cities}，无参数、无请求体。
     */
    @GetMapping("/cities")
    public R cities() {
        return lowPriceMapService.listCitiesForMap();
    }

    /**
     * 根据访问 IP 或显式城市名推断默认出发城市（地图首页定位）。
     * <p>前端：{@code GET /api/map/departure-from-ip?cityName=}，{@code cityName} 可选；无请求体。
     */
    @GetMapping("/departure-from-ip")
    public R departureFromIp(HttpServletRequest request,
                             @RequestParam(required = false) String cityName) {
        return lowPriceMapService.departureFromIp(request, cityName);
    }

    /**
     * 从指定出发城市到各目的地的低价航班汇总（地图气泡/列表）。
     * <p>前端：{@code GET /api/map/destinations?departureCityId=必填&minPrice=&maxPrice=}，后两者可选；无请求体。
     */
    @GetMapping("/destinations")
    public R destinations(@RequestParam Long departureCityId,
                          @RequestParam(required = false) Integer minPrice,
                          @RequestParam(required = false) Integer maxPrice) {
        return lowPriceMapService.listDestinations(departureCityId, minPrice, maxPrice);
    }

    /**
     * 某城市的风景图库（地图侧栏轮播等）。
     * <p>前端：{@code GET /api/map/city-gallery/{cityId}}，路径变量；无请求体。
     */
    @GetMapping("/city-gallery/{cityId}")
    public R cityGallery(@PathVariable Long cityId) {
        return lowPriceMapService.cityGallery(cityId);
    }
}
