package org.example.map;

import jakarta.servlet.http.HttpServletRequest;
import org.example.common.R;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 低价地图数据：城市坐标与机场标记、IP/手动推断出发地、目的地最低价聚合、城市图库（风景/攻略降级）。
 * <p>
 * {@link LowPriceMapController} 仅负责 HTTP 映射。
 */
@Service
public class LowPriceMapService {

    private static final String DEFAULT_FALLBACK_REASON = "fallback_hot_city";

    private final JdbcTemplate jdbcTemplate;

    public LowPriceMapService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** 地图用城市列表（含坐标、是否具备启用机场等）。 */
    public R listCitiesForMap() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select c.city_id as id, c.city_name as cityName, c.city_code as cityCode, "
                + "c.province_name as provinceName, c.is_capital as isCapital, "
                + "c.longitude as longitude, c.latitude as latitude, "
                + "exists(select 1 from t_airport a where a.city_id = c.city_id and a.status = 1) as hasAirport "
                + "from t_city c order by c.city_id asc"
        );
        return R.ok(rows);
    }

    /**
     * 推断默认出发城市：优先手动城市名，其次按 IP 启发，再省会/热门降级；返回体含 {@code clientIp}。
     */
    public R departureFromIp(HttpServletRequest request, String cityName) {
        String clientIp = extractClientIp(request);
        Map<String, Object> result = resolveDepartureCity(cityName, clientIp);
        result.put("clientIp", clientIp);
        return R.ok(result);
    }

    /**
     * 从出发城市出发、未来 30 天内可飞到达城市的最低票面及航班数，支持价格区间过滤，并标记全局最低价。
     */
    public R listDestinations(Long departureCityId, Integer minPrice, Integer maxPrice) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select "
                + "f.arrive_city_id as cityId, "
                + "c.city_name as cityName, "
                + "c.city_code as cityCode, "
                + "c.longitude as longitude, "
                + "c.latitude as latitude, "
                + "min(f.base_price) as minPrice, "
                + "count(*) as flightCount, "
                + "("
                + "  select ci.image_url from t_city_image ci "
                + "  where ci.city_id = f.arrive_city_id and ci.status = 1 "
                + "  order by ci.is_main desc, ci.sort asc, ci.image_id asc limit 1"
                + ") as cityImageUrl, "
                + "("
                + "  select s.cover_image_url from t_strategy s "
                + "  where s.city_id = f.arrive_city_id and s.status = 1 and coalesce(s.cover_image_url, '') <> '' "
                + "  order by s.create_time desc limit 1"
                + ") as strategyImageUrl, "
                + "("
                + "  select date(min(f2.depart_time)) from t_flight f2 "
                + "  where f2.status = 1 "
                + "    and f2.departure_city_id = f.departure_city_id "
                + "    and f2.arrive_city_id = f.arrive_city_id "
                + "    and f2.depart_time >= now() "
                + "    and date(f2.depart_time) between curdate() and date_add(curdate(), interval 30 day) "
                + "    and f2.base_price = ("
                + "      select min(f3.base_price) from t_flight f3 "
                + "      where f3.status = 1 "
                + "        and f3.departure_city_id = f.departure_city_id "
                + "        and f3.arrive_city_id = f.arrive_city_id "
                + "        and f3.depart_time >= now() "
                + "        and date(f3.depart_time) between curdate() and date_add(curdate(), interval 30 day)"
                + "    )"
                + ") as cheapestDepartDate "
                + "from t_flight f "
                + "join t_city c on c.city_id = f.arrive_city_id "
                + "where f.status = 1 and f.departure_city_id = ? "
                + "and f.depart_time >= now() "
                + "and date(f.depart_time) between curdate() and date_add(curdate(), interval 30 day) "
                + "group by f.arrive_city_id, c.city_name, c.city_code, c.longitude, c.latitude "
                + "order by minPrice asc, cityId asc",
            departureCityId
        );

        List<Map<String, Object>> filtered = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            int price = intValue(row.get("minPrice"));
            if (minPrice != null && price < minPrice) {
                continue;
            }
            if (maxPrice != null && price > maxPrice) {
                continue;
            }
            row.put("minPrice", price);
            row.put("imageUrl", pickImageUrl(row.get("cityImageUrl"), row.get("strategyImageUrl")));
            filtered.add(row);
        }
        Integer lowest = filtered.stream()
            .map(item -> intValue(item.get("minPrice")))
            .min(Comparator.naturalOrder())
            .orElse(null);
        for (Map<String, Object> item : filtered) {
            item.put("isLowest", lowest != null && intValue(item.get("minPrice")) == lowest);
        }
        return R.ok(filtered).put("lowestPrice", lowest);
    }

    /** 城市图库：优先 {@code t_city_image}，无则降级攻略封面。 */
    public R cityGallery(Long cityId) {
        List<Map<String, Object>> images = jdbcTemplate.queryForList(
            "select image_id as id, image_url as imageUrl, title, source_type as sourceType "
                + "from t_city_image where city_id = ? and status = 1 "
                + "order by is_main desc, sort asc, image_id asc limit 12",
            cityId
        );
        if (images.isEmpty()) {
            images = jdbcTemplate.queryForList(
                "select strategy_id as id, cover_image_url as imageUrl, title, 'STRATEGY' as sourceType "
                    + "from t_strategy where city_id = ? and status = 1 and coalesce(cover_image_url,'') <> '' "
                    + "order by create_time desc limit 12",
                cityId
            );
        }
        return R.ok(images);
    }

    private Map<String, Object> resolveDepartureCity(String preferredCityName, String clientIp) {
        if (preferredCityName != null && !preferredCityName.isBlank()) {
            Map<String, Object> byName = findCityByName(preferredCityName.trim());
            if (byName != null) {
                return ensureHasAirportOrFallback(byName, "manual_city");
            }
        }

        String hintedCity = ipHintCity(clientIp);
        if (hintedCity != null) {
            Map<String, Object> byIp = findCityByName(hintedCity);
            if (byIp != null) {
                return ensureHasAirportOrFallback(byIp, "ip_city");
            }
        }
        Map<String, Object> hot = hottestCity();
        hot.put("matchReason", DEFAULT_FALLBACK_REASON);
        return hot;
    }

    private Map<String, Object> ensureHasAirportOrFallback(Map<String, Object> city, String reason) {
        Long cityId = longValue(city.get("cityId"));
        String province = str(city.get("provinceName"));
        if (cityId != null && hasAirport(cityId)) {
            city.put("matchReason", reason);
            return city;
        }
        if (!province.isBlank()) {
            List<Map<String, Object>> capitals = jdbcTemplate.queryForList(
                "select city_id as cityId, city_name as cityName, city_code as cityCode, province_name as provinceName "
                    + "from t_city where province_name = ? and is_capital = 1 order by city_id asc limit 1",
                province
            );
            if (!capitals.isEmpty()) {
                Map<String, Object> cap = capitals.get(0);
                Long capId = longValue(cap.get("cityId"));
                if (capId != null && hasAirport(capId)) {
                    cap.put("matchReason", "province_capital_fallback");
                    return cap;
                }
            }
        }
        Map<String, Object> hot = hottestCity();
        hot.put("matchReason", DEFAULT_FALLBACK_REASON);
        return hot;
    }

    private Map<String, Object> hottestCity() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select c.city_id as cityId, c.city_name as cityName, c.city_code as cityCode, "
                + "c.province_name as provinceName, count(f.flight_id) as flightCount "
                + "from t_city c "
                + "left join t_flight f on f.departure_city_id = c.city_id and f.status = 1 "
                + "where exists(select 1 from t_airport a where a.city_id = c.city_id and a.status = 1) "
                + "group by c.city_id, c.city_name, c.city_code, c.province_name "
                + "order by flightCount desc, c.city_id asc limit 1"
        );
        if (!rows.isEmpty()) {
            return rows.get(0);
        }
        return new HashMap<>(Map.of("cityId", 1L, "cityName", "北京", "cityCode", "BJS", "provinceName", "北京市"));
    }

    private Map<String, Object> findCityByName(String cityName) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select city_id as cityId, city_name as cityName, city_code as cityCode, province_name as provinceName "
                + "from t_city where city_name = ? limit 1",
            cityName
        );
        if (!rows.isEmpty()) {
            return rows.get(0);
        }
        List<Map<String, Object>> fuzzy = jdbcTemplate.queryForList(
            "select city_id as cityId, city_name as cityName, city_code as cityCode, province_name as provinceName "
                + "from t_city where city_name like ? order by city_id asc limit 1",
            "%" + cityName + "%"
        );
        return fuzzy.isEmpty() ? null : fuzzy.get(0);
    }

    private boolean hasAirport(Long cityId) {
        Integer count = jdbcTemplate.queryForObject(
            "select count(*) from t_airport where city_id = ? and status = 1",
            Integer.class,
            cityId
        );
        return count != null && count > 0;
    }

    private String ipHintCity(String ip) {
        if (ip == null || ip.isBlank()) {
            return null;
        }
        if (ip.startsWith("127.") || ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("0:")) {
            return "上海";
        }
        return null;
    }

    private String extractClientIp(HttpServletRequest request) {
        String[] headers = new String[]{"X-Forwarded-For", "X-Real-IP", "Proxy-Client-IP", "WL-Proxy-Client-IP"};
        for (String h : headers) {
            String value = request.getHeader(h);
            if (value != null && !value.isBlank() && !"unknown".equalsIgnoreCase(value)) {
                int comma = value.indexOf(',');
                return comma > 0 ? value.substring(0, comma).trim() : value.trim();
            }
        }
        String remote = request.getRemoteAddr();
        return remote == null ? "" : remote.trim();
    }

    private static int intValue(Object v) {
        if (v instanceof Number n) {
            return (int) Math.round(n.doubleValue());
        }
        try {
            return Integer.parseInt(str(v));
        } catch (Exception e) {
            return 0;
        }
    }

    private static Long longValue(Object v) {
        if (v instanceof Number n) {
            return n.longValue();
        }
        try {
            return Long.parseLong(str(v));
        } catch (Exception e) {
            return null;
        }
    }

    private static String pickImageUrl(Object cityImageUrl, Object strategyImageUrl) {
        String city = str(cityImageUrl);
        if (!city.isBlank()) {
            return city;
        }
        return str(strategyImageUrl);
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }
}
