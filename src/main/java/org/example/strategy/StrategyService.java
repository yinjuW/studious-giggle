package org.example.strategy;

import jakarta.servlet.http.HttpServletRequest;
import org.example.common.R;
import org.example.common.SessionUserIds;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 用户端攻略业务：列表、详情（浏览量 +1）、点赞/取消、收藏/取消、我的收藏列表。
 * <p>
 * {@link StrategyController} 仅负责路由与 {@link R} 转发。
 */
@Service
public class StrategyService {
    private final JdbcTemplate jdbcTemplate;

    public StrategyService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** 上架攻略列表，支持按城市、类型筛选；列表项带摘要与缺省封面。 */
    public R listStrategies(Long cityId, String type) {
        StringBuilder sql = new StringBuilder(
            "select "
                + "s.strategy_id as id, "
                + "s.city_id as cityId, "
                + "c.city_name as cityName, "
                + "s.title as title, "
                + "s.content as content, "
                + "s.cover_image_url as coverImageUrl, "
                + "s.type as type, "
                + "s.view_count as viewCount, "
                + "(select count(1) from t_strategy_like sl where sl.strategy_id = s.strategy_id) as likeCount, "
                + "(select count(1) from t_strategy_collect sc where sc.strategy_id = s.strategy_id) as collectCount "
                + "from t_strategy s "
                + "join t_city c on c.city_id = s.city_id "
                + "where s.status = 1"
        );
        List<Object> args = new ArrayList<>();
        if (cityId != null) {
            sql.append(" and s.city_id = ?");
            args.add(cityId);
        }
        if (type != null && !type.isBlank()) {
            sql.append(" and s.type = ?");
            args.add(type.trim());
        }
        sql.append(" order by s.view_count desc, s.strategy_id desc");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql.toString(), args.toArray());
        applyListPresentation(rows);
        return R.ok(rows);
    }

    /** 无封面或占位外链时使用本地轮播图，保证列表/详情始终有可展示地址。 */
    private static String defaultStrategyCover(long strategyId) {
        int slot = (int) ((strategyId - 1) % 7 + 1);
        return "/jpg/hotel_seed_" + slot + ".jpg";
    }

    private static String presentationCover(String rawCover, long strategyId) {
        if (rawCover == null || rawCover.isBlank()) {
            return defaultStrategyCover(strategyId);
        }
        String t = rawCover.trim();
        if (t.toLowerCase(Locale.ROOT).contains("picsum.photos")) {
            return defaultStrategyCover(strategyId);
        }
        return t;
    }

    /** 攻略详情：浏览量 +1，不存在时返回空 Map。 */
    public R getStrategyDetail(long strategyId) {
        jdbcTemplate.update(
            "update t_strategy set view_count = view_count + 1, update_time = now() where strategy_id = ? and status = 1",
            strategyId
        );
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select "
                + "s.strategy_id as id, "
                + "s.city_id as cityId, "
                + "c.city_name as cityName, "
                + "s.title as title, "
                + "s.content as content, "
                + "s.cover_image_url as coverImageUrl, "
                + "s.type as type, "
                + "s.view_count as viewCount, "
                + "(select count(1) from t_strategy_like sl where sl.strategy_id = s.strategy_id) as likeCount, "
                + "(select count(1) from t_strategy_collect sc where sc.strategy_id = s.strategy_id) as collectCount "
                + "from t_strategy s join t_city c on c.city_id = s.city_id "
                + "where s.status = 1 and s.strategy_id = ?",
            strategyId
        );
        if (rows.isEmpty()) {
            return R.ok(Map.of());
        }
        Map<String, Object> row = rows.get(0);
        String strategyCover = row.get("coverImageUrl") == null ? "" : String.valueOf(row.get("coverImageUrl")).trim();
        row.put("coverImageUrl", presentationCover(strategyCover, strategyId));
        return R.ok(row);
    }

    /** 当前用户点赞（幂等 insert ignore）。 */
    public R likeStrategy(long strategyId, HttpServletRequest request) {
        Long userId = currentUserId(request);
        jdbcTemplate.update(
            "insert ignore into t_strategy_like(user_id, strategy_id, create_time) values(?,?,now())",
            userId, strategyId
        );
        return R.ok();
    }

    /** 取消点赞。 */
    public R unlikeStrategy(long strategyId, HttpServletRequest request) {
        Long userId = currentUserId(request);
        jdbcTemplate.update(
            "delete from t_strategy_like where user_id = ? and strategy_id = ?",
            userId, strategyId
        );
        return R.ok();
    }

    /** 当前用户收藏（幂等 insert ignore）。 */
    public R collectStrategy(long strategyId, HttpServletRequest request) {
        Long userId = currentUserId(request);
        jdbcTemplate.update(
            "insert ignore into t_strategy_collect(user_id, strategy_id, create_time) values(?,?,now())",
            userId, strategyId
        );
        return R.ok();
    }

    /** 取消收藏。 */
    public R uncollectStrategy(long strategyId, HttpServletRequest request) {
        Long userId = currentUserId(request);
        jdbcTemplate.update(
            "delete from t_strategy_collect where user_id = ? and strategy_id = ?",
            userId, strategyId
        );
        return R.ok();
    }

    /** 当前用户已收藏攻略列表（含摘要与缺省封面）。 */
    public R listMyCollections(HttpServletRequest request) {
        Long userId = currentUserId(request);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select "
                + "s.strategy_id as id, s.title as title, s.content as content, s.cover_image_url as coverImageUrl, "
                + "s.type as type, s.view_count as viewCount, "
                + "c.city_name as cityName, sc.create_time as collectTime "
                + "from t_strategy_collect sc "
                + "join t_strategy s on s.strategy_id = sc.strategy_id and s.status = 1 "
                + "join t_city c on c.city_id = s.city_id "
                + "where sc.user_id = ? order by sc.create_time desc",
            userId
        );
        applyListPresentation(rows);
        return R.ok(rows);
    }

    private void applyListPresentation(List<Map<String, Object>> rows) {
        for (Map<String, Object> row : rows) {
            Long id = ((Number) row.get("id")).longValue();
            String content = row.get("content") == null ? "" : String.valueOf(row.get("content"));
            String strategyCover = row.get("coverImageUrl") == null ? "" : String.valueOf(row.get("coverImageUrl")).trim();
            row.put("coverImageUrl", presentationCover(strategyCover, id));
            row.put("summary", content.length() > 80 ? content.substring(0, 80) + "..." : content);
        }
    }

    private Long currentUserId(HttpServletRequest request) {
        return SessionUserIds.requireUserId(request);
    }
}
