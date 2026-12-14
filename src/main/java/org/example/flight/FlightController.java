package org.example.flight;

import org.example.common.R;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 【本类负责】
 * 1. 多条件搜索航班列表（含日期兜底等逻辑由服务层实现）。
 * 2. 单航班余座/可售情况。
 * 3. 航班动态列表（按航班号、日期筛选）。
 * 接口前缀：/api/flights，均为 GET、免登录（除非全局拦截器另有规则）。业务在 FlightService。
 *
 * 【涉及前端】src/main/resources/flight/src/views/
 * - FlightSearch.vue：/flights（搜索）
 * - FlightStatus.vue：/flight-status（动态）
 * - Booking.vue 等：余座类接口在下单前调用
 */
@RestController
@RequestMapping("/api/flights")
public class FlightController {
    private final FlightService flightService;

    /** 注入用户端航班查询服务。 */
    public FlightController(FlightService flightService) {
        this.flightService = flightService;
    }

    /**
     * 用户端多条件搜索航班列表（查）。
     * <p>
     * 路径 {@code GET /api/flights/search}；支持两套参数别名（{@code from}/{@code to}/{@code date} 与
     * {@code departureCityId}/{@code arriveCityId}/{@code departDate}）；可筛选航司名、舱位（JSON 包含判断）。
     *
     * @param from             出发城市 ID，可选
     * @param to               到达城市 ID，可选
     * @param date             起飞日期，可选
     * @param airlineName      航司名称模糊，可选
     * @param cabinType        舱位类型，可选
     * @param departureCityId  与 {@code from} 二选一别名
     * @param arriveCityId     与 {@code to} 二选一别名
     * @param departDate       与 {@code date} 二选一别名
     * @param dateFlexDays       可选；{@code 0} 禁用「所选日无直飞/无联程结果」时的邻近日期直飞兜底；不传则前后各 {@code 30} 天；显式传入时单侧最大 {@code 60}（与 {@link FlightService} 一致）
     * @return {@link R} 的 data 为航班行列表（含 price、seats 等前端约定字段）；若启用日期兜底，额外返回 {@code dateFallbackUsed=true}
     */
    @GetMapping("/search")
    public R search(
            @RequestParam(required = false) Long from,
            @RequestParam(required = false) Long to,
            @RequestParam(required = false) String date,
            @RequestParam(required = false) String airlineName,
            @RequestParam(required = false) String cabinType,
            @RequestParam(required = false) Long departureCityId,
            @RequestParam(required = false) Long arriveCityId,
            @RequestParam(required = false) String departDate,
            @RequestParam(required = false) Long departureAirportId,
            @RequestParam(required = false) Long arriveAirportId,
            @RequestParam(required = false) Integer dateFlexDays
    ) {
        // 业务查询全部在 FlightService：合并参数别名、SQL 筛选、无结果时是否按邻近日期重试等
        FlightService.FlightSearchResult out = flightService.searchFlights(
            from, to, date, airlineName, cabinType, departureCityId, arriveCityId, departDate,
            departureAirportId, arriveAirportId, dateFlexDays
        );
        // 统一响应体：成功时 code=0，data 为航班列表（每行含价格、余座等前端字段）
        R r = R.ok(out.rows());
        // 若服务层在「所选日无直飞/联程」时改查了附近日期，打标便于前端提示用户实际展示的是哪一天的数据
        if (out.dateFallbackUsed()) {
            r.put("dateFallbackUsed", true);
        }
        return r;
    }

    /**
     * 用户端查询单航班票价与按锁座估算的余座（查）。
     * <p>
     * 路径 {@code GET /api/flights/{flightId}/availability}；仅 {@code status = 1} 的航班；余座由常量上限减锁座估算。
     *
     * @param flightId 航班 ID
     * @return {@link R} 的 data 为单行 Map（id、分项价、总价、seats）
     */
    @GetMapping("/{flightId}/availability")
    public R availability(@PathVariable Long flightId) {
        return R.ok(flightService.getFlightAvailability(flightId));
    }

    /**
     * 用户端航班动态列表（查）：准点/延误等展示用，可按航班号、日期过滤。
     * <p>
     * 路径 {@code GET /api/flights/status}。
     *
     * @param flightNo 航班号模糊（已转大写拼接 SQL），可选
     * @param date     起飞日期，可选
     * @return {@link R} 的 data 为动态行列表
     */
    @GetMapping("/status")
    public R flightStatus(
            @RequestParam(required = false) String flightNo,
            @RequestParam(required = false) String date
    ) {
        return R.ok(flightService.listFlightStatus(flightNo, date));
    }
}
