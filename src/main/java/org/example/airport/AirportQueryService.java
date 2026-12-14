package org.example.airport;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 用户端机场查询：按城市列出启用机场、关键字模糊搜索（无管理端鉴权）。
 */
@Service
public class AirportQueryService {
    private final JdbcTemplate jdbcTemplate;

    public AirportQueryService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 某城市下已启用机场，名称排序。
     */
    public List<Map<String, Object>> listByCityId(long cityId) {
        return jdbcTemplate.queryForList(
            "select a.airport_id as id, a.airport_name as airportName, a.airport_code as iataCode, "
                + "a.city_id as cityId, coalesce(c.city_name, '') as cityName "
                + "from t_airport a left join t_city c on c.city_id = a.city_id "
                + "where a.city_id = ? and a.status = 1 "
                + "order by a.airport_name",
            cityId
        );
    }

    /**
     * 按主键查询启用机场（用于深链回填下拉）。
     */
    public Map<String, Object> getById(long airportId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select a.airport_id as id, a.airport_name as airportName, a.airport_code as iataCode, "
                + "a.city_id as cityId, coalesce(c.city_name, '') as cityName "
                + "from t_airport a left join t_city c on c.city_id = a.city_id "
                + "where a.airport_id = ? and a.status = 1",
            airportId
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    /**
     * 跨城市模糊搜索：机场名、IATA、城市名；用于首页/查询页「机场框」远程联想。
     *
     * @param q     关键字，空则返回最近若干条（仍限制条数）
     * @param limit 最大条数，上限 80
     */
    public List<Map<String, Object>> search(String q, int limit) {
        int lim = Math.min(Math.max(limit, 1), 80);
        StringBuilder sql = new StringBuilder(
            "select a.airport_id as id, a.airport_name as airportName, a.airport_code as iataCode, "
                + "a.city_id as cityId, coalesce(c.city_name, '') as cityName "
                + "from t_airport a left join t_city c on c.city_id = a.city_id "
                + "where a.status = 1 "
        );
        List<Object> args = new ArrayList<>();
        if (q != null && !q.isBlank()) {
            String kw = "%" + q.trim() + "%";
            sql.append(" and (a.airport_name like ? or a.airport_code like ? or c.city_name like ?) ");
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        sql.append(" order by coalesce(c.city_name, ''), a.airport_name limit ").append(lim);
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }
}
