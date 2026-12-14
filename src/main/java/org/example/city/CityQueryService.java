package org.example.city;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 用户端城市只读查询：全量城市列表（免登录场景），数据来自 {@code t_city}。
 * <p>
 * {@link CityController} 仅封装 {@link org.example.common.R}。
 */
@Service
public class CityQueryService {

    private final JdbcTemplate jdbcTemplate;

    public CityQueryService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 查询全部城市，按 {@code city_id} 升序。
     *
     * @return 每行含 {@code id}、{@code cityName}
     */
    public List<Map<String, Object>> listAllCities() {
        String sql = "select city_id as id, city_name as cityName from t_city order by city_id asc";
        return jdbcTemplate.queryForList(sql);
    }
}
