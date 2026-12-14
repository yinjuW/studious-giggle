package org.example.city;

import org.example.common.R;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 【本类负责】
 * 1. 返回启用城市全量列表，供航班查询、酒店筛选等下拉使用。
 * 接口前缀：/api/cities，GET、免登录、无请求体。业务在 CityQueryService。
 *
 * 【涉及前端】多处共用，例如 src/main/resources/flight/src/views/FlightSearch.vue、Hotel 相关页、Map.vue 等。
 */
@RestController
@RequestMapping("/api/cities")
public class CityController {

    private final CityQueryService cityQueryService;

    public CityController(CityQueryService cityQueryService) {
        this.cityQueryService = cityQueryService;
    }

    /** 全量城市列表。 */
    @GetMapping
    public R list() {
        return R.ok(cityQueryService.listAllCities());
    }
}
