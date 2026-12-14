package org.example.admin.dashboard;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 管理端控制台统计与报表数据：从原 {@code AdminService} 按领域拆出，职责与拆分前 SQL 及对外行为保持一致。
 */
@Service
public class AdminDashboardService {
    private final JdbcTemplate jdbcTemplate;

    public AdminDashboardService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 获取后台仪表盘统计数据（航班/用户/订单/支付/候补等）。
     *
     * @return 统计结果 Map，包含多个业务维度的数量与订单状态分布等字段。
     */
    public Map<String, Object> dashboardStats() {
        Map<String, Object> data = new HashMap<>();
        data.put("totalFlights", queryCount("select count(*) from t_flight where status = 1"));
        data.put("totalUsers", queryCount("select count(*) from t_user where status = 1"));
        data.put("totalOrders", queryCount("select count(*) from t_flight_order"));
        data.put("pendingWaitlists", queryCount("select count(*) from t_waitlist where waitlist_status = 'PENDING'"));
        // 小卡统计：与订单状态分布保持同一套 order_status 映射
        data.put("pendingPayments", queryCount("select count(*) from t_flight_order where order_status = 'PENDING'"));
        data.put("todayOrders", queryCount("select count(*) from t_flight_order where date(create_time) = curdate()"));
        data.put("todayUsers", queryCount("select count(*) from t_user where date(create_time) = curdate()"));
        data.put(
            "todayFailedPayments",
            queryCount(
                "select count(*) from t_payment where pay_status = 'FAIL' "
                    + "and date(coalesce(pay_time, update_time, create_time)) = curdate()"
            )
        );
        // 酒店交易模块已下线：保留统计字段但固定为 0，避免旧前端字段读取报错
        data.put("totalHotelOrders", 0L);
        data.put("totalPackageOrders", 0L);
        BigDecimal revenue = jdbcTemplate.queryForObject(
            "select coalesce(sum(total_amount), 0) from t_flight_order where order_status = 'PAID'",
            BigDecimal.class
        );
        data.put("totalRevenue", revenue == null ? BigDecimal.ZERO : revenue);

        // 订单状态分布：严格按你提供的 SQL 映射字段（PENDING/PAID/COMPLETED/CANCELLED/REFUNDED）
        String orderStatusSql =
            "SELECT "
                + "  CASE order_status "
                + "    WHEN 'PENDING' THEN '待支付' "
                + "    WHEN 'CREATED' THEN '待支付' "
                + "    WHEN 'PAID' THEN '已支付' "
                + "    WHEN 'CHECKED_IN' THEN '已值机' "
                + "    WHEN 'COMPLETED' THEN '已完成' "
                + "    WHEN 'CANCELLED' THEN '已取消' "
                + "    WHEN 'REFUNDED' THEN '已退款' "
                + "  END AS status_name, "
                + "  COUNT(*) AS count "
                + "FROM t_flight_order "
                + "GROUP BY order_status";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(orderStatusSql);
        Map<String, Object> orderStatusCounts = new HashMap<>();
        for (Map<String, Object> row : rows) {
            String statusName = String.valueOf(row.get("status_name"));
            Object cntObj = row.get("count");
            long cnt = cntObj == null ? 0L : ((Number) cntObj).longValue();
            if (statusName != null && !statusName.isBlank() && !"null".equalsIgnoreCase(statusName)) {
                Object prevObj = orderStatusCounts.get(statusName);
                long prev = prevObj instanceof Number ? ((Number) prevObj).longValue() : 0L;
                orderStatusCounts.put(statusName, prev + cnt);
            }
        }
        data.put("orderStatusCounts", orderStatusCounts);
        return data;
    }

    /**
     * 获取仪表盘趋势图数据（近7天订单量/用户增长、航班销量TOP5）。
     */
    public Map<String, Object> dashboardTrends() {
        Map<String, Object> result = new HashMap<>();

        List<Map<String, Object>> orderRows = jdbcTemplate.queryForList(
            "select date(create_time) as d, count(*) as c "
                + "from t_flight_order where create_time >= date_sub(curdate(), interval 6 day) "
                + "group by date(create_time)"
        );
        List<Map<String, Object>> userRows = jdbcTemplate.queryForList(
            "select date(create_time) as d, count(*) as c "
                + "from t_user where create_time >= date_sub(curdate(), interval 6 day) "
                + "group by date(create_time)"
        );
        Map<String, Long> orderMap = new HashMap<>();
        Map<String, Long> userMap = new HashMap<>();
        for (Map<String, Object> row : orderRows) {
            orderMap.put(String.valueOf(row.get("d")), ((Number) row.get("c")).longValue());
        }
        for (Map<String, Object> row : userRows) {
            userMap.put(String.valueOf(row.get("d")), ((Number) row.get("c")).longValue());
        }

        List<String> days = new ArrayList<>();
        List<Long> orderSeries = new ArrayList<>();
        List<Long> userSeries = new ArrayList<>();
        List<Map<String, Object>> daysList = jdbcTemplate.queryForList(
            "select date_format(date_sub(curdate(), interval n day), '%Y-%m-%d') as d "
                + "from (select 6 n union all select 5 union all select 4 union all select 3 union all select 2 union all select 1 union all select 0) t "
                + "order by d asc"
        );
        for (Map<String, Object> row : daysList) {
            String d = String.valueOf(row.get("d"));
            days.add(d);
            orderSeries.add(orderMap.getOrDefault(d, 0L));
            userSeries.add(userMap.getOrDefault(d, 0L));
        }

        List<Map<String, Object>> salesTop = jdbcTemplate.queryForList(
            "select f.flight_no as flightNo, count(*) as sales "
                + "from t_flight_order o join t_flight f on f.flight_id = o.flight_id "
                + "where o.order_status in ('PAID','COMPLETED') "
                + "group by f.flight_no order by sales desc limit 5"
        );

        result.put("days", days);
        result.put("orderSeries", orderSeries);
        result.put("userSeries", userSeries);
        result.put("flightSalesTop", salesTop);
        return result;
    }

    /**
     * 控制台报表导出数据（按时间范围）。
     */
    public Map<String, Object> dashboardReportData(String startDate, String endDate) {
        String start = (startDate == null || startDate.isBlank()) ? "1970-01-01" : startDate.trim();
        String end = (endDate == null || endDate.isBlank()) ? "2999-12-31" : endDate.trim();
        String endNext = end + " 23:59:59";

        Map<String, Object> result = new HashMap<>();
        Map<String, Object> summary = new HashMap<>();
        summary.put("startDate", start);
        summary.put("endDate", end);
        Long orderCount = jdbcTemplate.queryForObject(
            "select count(*) from t_flight_order where create_time >= ? and create_time <= ?",
            Long.class,
            start + " 00:00:00",
            endNext
        );
        summary.put("orderCount", orderCount == null ? 0L : orderCount);
        Long paidOrderCount = jdbcTemplate.queryForObject(
            "select count(*) from t_flight_order where order_status in ('PAID','COMPLETED') and create_time >= ? and create_time <= ?",
            Long.class,
            start + " 00:00:00",
            endNext
        );
        summary.put("paidOrderCount", paidOrderCount == null ? 0L : paidOrderCount);
        BigDecimal revenue = jdbcTemplate.queryForObject(
            "select coalesce(sum(total_amount),0) from t_flight_order where order_status in ('PAID','COMPLETED') and create_time >= ? and create_time <= ?",
            BigDecimal.class,
            start + " 00:00:00",
            endNext
        );
        summary.put("revenue", revenue == null ? BigDecimal.ZERO : revenue);
        Long newUsers = jdbcTemplate.queryForObject(
            "select count(*) from t_user where create_time >= ? and create_time <= ?",
            Long.class,
            start + " 00:00:00",
            endNext
        );
        summary.put("newUsers", newUsers == null ? 0L : newUsers);
        result.put("summary", summary);

        List<Map<String, Object>> trendRows = jdbcTemplate.queryForList(
            "select date(o.create_time) as d, count(*) as orderCount, "
                + "(select count(*) from t_user u where date(u.create_time)=date(o.create_time)) as userCount "
                + "from t_flight_order o where o.create_time >= ? and o.create_time <= ? "
                + "group by date(o.create_time) order by d asc",
            start + " 00:00:00",
            endNext
        );
        result.put("trendRows", trendRows);

        List<Map<String, Object>> topRows = jdbcTemplate.queryForList(
            "select f.flight_no as flightNo, count(*) as sales, coalesce(sum(o.total_amount),0) as amount "
                + "from t_flight_order o join t_flight f on f.flight_id=o.flight_id "
                + "where o.order_status in ('PAID','COMPLETED') and o.create_time >= ? and o.create_time <= ? "
                + "group by f.flight_no order by sales desc limit 20",
            start + " 00:00:00",
            endNext
        );
        result.put("topRows", topRows);
        return result;
    }

    private Long queryCount(String sql) {
        Long count = jdbcTemplate.queryForObject(sql, (rs, rowNum) -> rs.getLong(1));
        return count == null ? 0L : count;
    }
}
