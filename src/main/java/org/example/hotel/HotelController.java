package org.example.hotel;

import org.example.admin.commerce.AdminCommerceService;
import org.example.common.R;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 【本类负责】
 * 1. 用户端酒店列表与条件搜索（名称、城市、星级等）。
 * 2. 酒店详情（路径变量 hotelId）。
 * 不要求管理员权限；查询 SQL 与字段映射复用 AdminCommerceService。
 * 接口前缀：/api/hotels，GET。部分统计用 JdbcTemplate 在本类内拼装。
 *
 * 【涉及前端】src/main/resources/flight/src/views/Hotels.vue；Strategy.vue 中酒店展示模式也会调酒店列表接口。
 */
@RestController
@RequestMapping("/api/hotels")
public class HotelController {

    private final AdminCommerceService commerceService;
    private final JdbcTemplate jdbcTemplate;

    public HotelController(AdminCommerceService commerceService, JdbcTemplate jdbcTemplate) {
        this.commerceService = commerceService;
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 酒店列表/搜索。
     * <p>前端：{@code GET /api/hotels?hotelName=&cityId=&city=&starLevel=}，参数均可选；无请求体。
     */
    @GetMapping
    public R search(
            @RequestParam(required = false) String hotelName,
            @RequestParam(required = false) Long cityId,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) Integer starLevel
    ) {
        List<Map<String, Object>> list = commerceService.listHotels(hotelName, cityId, city, starLevel);
        if (list.isEmpty()) {
            return R.ok(list);
        }

        // 主图优先：仅从 t_hotel_image 查 is_main=1（不 JOIN、不联表统计）
        Set<Long> hotelIds = new java.util.HashSet<>();
        for (Map<String, Object> row : list) {
            Object idObj = row.get("id");
            if (idObj instanceof Number n) {
                hotelIds.add(n.longValue());
            }
        }

        Map<Long, String> imageUrlMap = new HashMap<>();
        if (!hotelIds.isEmpty()) {
            String placeholders = String.join(",", java.util.Collections.nCopies(hotelIds.size(), "?"));
            List<Object> args = new ArrayList<>(hotelIds);
            List<Map<String, Object>> imgRows = jdbcTemplate.queryForList(
                // 查询每个酒店的主图信息（is_main=1），用于列表封面展示
                "select hotel_id as hotelId, image_url as imageUrl " +
                    "from t_hotel_image where is_main = 1 and hotel_id in (" + placeholders + ")",
                args.toArray()
            );
            for (Map<String, Object> r : imgRows) {
                Object hidObj = r.get("hotelId");
                Object urlObj = r.get("imageUrl");
                if (hidObj instanceof Number n) {
                    imageUrlMap.put(n.longValue(), urlObj == null ? null : String.valueOf(urlObj));
                }
            }
        }

        // 挂回 mainImageUrl + imageUrl（两种字段名兼容），以及 originalPrice（视觉展示字段）
        for (Map<String, Object> item : list) {
            Object idObj = item.get("id");
            if (idObj instanceof Number n) {
                String url = imageUrlMap.get(n.longValue());
                item.put("mainImageUrl", url);
                item.put("imageUrl", url);
            } else {
                item.put("mainImageUrl", null);
                item.put("imageUrl", null);
            }

            Object priceObj = item.get("price");
            double p = priceObj instanceof Number ? ((Number) priceObj).doubleValue() : 0d;
            item.put("originalPrice", p > 0 ? Math.round(p * 1.35) : 0);
        }
        return R.ok(list);
    }

    /**
     * 酒店详情（含主图等展示字段加工）。
     * <p>前端：{@code GET /api/hotels/{hotelId}}，路径变量；无查询参数、无请求体。
     */
    @GetMapping("/{hotelId}")
    public R detail(@PathVariable long hotelId) {
        Map<String, Object> row = commerceService.getHotel(hotelId);
        // 主图：is_main=1
        String imageUrl = null;
        try {
            imageUrl = jdbcTemplate.queryForObject(
                // 查询单个酒店主图（is_main=1），用于详情页封面展示
                "select image_url from t_hotel_image where hotel_id = ? and is_main = 1 limit 1",
                String.class,
                hotelId
            );
        } catch (Exception ignored) {
            imageUrl = null;
        }
        row.put("mainImageUrl", imageUrl);
        row.put("imageUrl", imageUrl);
        Object priceObj = row.get("price");
        double p = priceObj instanceof Number ? ((Number) priceObj).doubleValue() : 0d;
        row.put("originalPrice", p > 0 ? Math.round(p * 1.35) : 0);
        return R.ok(row);
    }
}

