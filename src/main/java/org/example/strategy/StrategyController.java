package org.example.strategy;

import jakarta.servlet.http.HttpServletRequest;
import org.example.common.R;
import org.springframework.web.bind.annotation.*;

/**
 * 【本类负责】
 * 1. 攻略列表（可按城市、类型筛选）、详情（含浏览量等服务层副作用）。
 * 2. 点赞、收藏、取消收藏、我的收藏列表。
 * 接口前缀：/api/strategy。业务在 StrategyService；点赞/收藏需登录。
 *
 * 【涉及前端】src/main/resources/flight/src/views/Strategy.vue、StrategyDetail.vue；路由 /strategies、/strategies/:id
 */
@RestController
@RequestMapping("/api/strategy")
public class StrategyController {

    private final StrategyService strategyService;

    public StrategyController(StrategyService strategyService) {
        this.strategyService = strategyService;
    }

    /**
     * 攻略列表，可按城市、类型筛选。
     * <p>前端：{@code GET /api/strategy?cityId=&type=}，两参数均可选；无请求体。
     */
    @GetMapping
    public R list(@RequestParam(required = false) Long cityId,
                  @RequestParam(required = false) String type) {
        return strategyService.listStrategies(cityId, type);
    }

    /**
     * 攻略详情（含浏览量累加等副作用见服务层）。
     * <p>前端：{@code GET /api/strategy/{strategyId}}，路径变量；无请求体。
     */
    @GetMapping("/{strategyId}")
    public R detail(@PathVariable long strategyId) {
        return strategyService.getStrategyDetail(strategyId);
    }

    /**
     * 点赞攻略（幂等）；路径变量 {@code strategyId}；无请求体；需登录。
     */
    @PostMapping("/{strategyId}/like")
    public R like(@PathVariable long strategyId, HttpServletRequest request) {
        return strategyService.likeStrategy(strategyId, request);
    }

    /** 取消点赞；路径变量；无请求体；需登录。 */
    @DeleteMapping("/{strategyId}/like")
    public R unlike(@PathVariable long strategyId, HttpServletRequest request) {
        return strategyService.unlikeStrategy(strategyId, request);
    }

    /** 收藏攻略（幂等）；无请求体；需登录。 */
    @PostMapping("/{strategyId}/collect")
    public R collect(@PathVariable long strategyId, HttpServletRequest request) {
        return strategyService.collectStrategy(strategyId, request);
    }

    /** 取消收藏；无请求体；需登录。 */
    @DeleteMapping("/{strategyId}/collect")
    public R uncollect(@PathVariable long strategyId, HttpServletRequest request) {
        return strategyService.uncollectStrategy(strategyId, request);
    }

    /**
     * 当前用户已收藏攻略列表。
     * <p>前端：{@code GET /api/strategy/collections/me}，无查询参数、无请求体；需登录。
     */
    @GetMapping("/collections/me")
    public R myCollections(HttpServletRequest request) {
        return strategyService.listMyCollections(request);
    }
}
