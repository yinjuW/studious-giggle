package org.example.flight;

import org.example.admin.support.JdbcSchemaDdl;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 用户端航班查询服务：条件搜索、单航班余座与价格、航班动态列表；数据来自 {@code t_flight}、{@code t_city}、{@code t_seat_hold} 等。
 * <p>
 * {@link FlightController} 仅负责参数绑定与 {@link org.example.common.R} 封装。
 */
@Service
public class FlightService {
    /** 用户未传 {@code dateFlexDays} 时：严格日无结果则按起飞日向前/后各扩展的天数（仅直飞）。 */
    private static final int DEFAULT_DATE_FALLBACK_DAYS_EACH_SIDE = 30;

    /** 显式传入 {@code dateFlexDays} 时允许的上限（单侧天数），防止单次查询窗口过大。 */
    private static final int MAX_DATE_FALLBACK_DAYS_EACH_SIDE = 60;

    private final JdbcTemplate jdbcTemplate;

    /** 缓存：当前库 {@code t_flight} 是否已补机场列（避免旧库跑新 SQL 直接 500）。 */
    private volatile Boolean flightAirportColumnsPresent;

    /**
     * 航班搜索结果：列表行与是否因「所选日无票」而启用了邻近日期兜底（直飞）。
     *
     * @param rows               航班行（与前端列表约定一致）
     * @param dateFallbackUsed   为 true 表示当前列表来自邻近日期扩展，非用户所选起飞日严格匹配
     */
    public record FlightSearchResult(List<Map<String, Object>> rows, boolean dateFallbackUsed) {
    }

    /**
     * @param jdbcTemplate Spring JDBC 模板，用于执行查询 SQL
     */
    public FlightService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private boolean hasFlightAirportColumns() {
        Boolean cached = flightAirportColumnsPresent;
        if (cached != null) {
            return cached;
        }
        synchronized (this) {
            if (flightAirportColumnsPresent != null) {
                return flightAirportColumnsPresent;
            }
            boolean ok = JdbcSchemaDdl.hasColumn(jdbcTemplate, "t_flight", "departure_airport_id")
                && JdbcSchemaDdl.hasColumn(jdbcTemplate, "t_flight", "arrive_airport_id");
            flightAirportColumnsPresent = ok;
            return ok;
        }
    }

    /**
     * 用户端多条件搜索航班（查）：拼装 WHERE 与排序，返回列表 Map。
     *
     * @param from             出发城市 ID，可与 {@code departureCityId} 择一
     * @param to               到达城市 ID，可与 {@code arriveCityId} 择一
     * @param date             起飞日期，可与 {@code departDate} 择一
     * @param airlineName      航司名模糊条件，可选
     * @param cabinType        舱位，参与 {@code json_contains(cabin_types)}，可选
     * @param departureCityId  出发城市 ID 别名
     * @param arriveCityId     到达城市 ID 别名
     * @param departDate       日期别名
     * @param dateFlexDays     可选；{@code 0} 表示禁用邻近日期兜底；{@code null} 表示严格日无结果时按 {@link #DEFAULT_DATE_FALLBACK_DAYS_EACH_SIDE} 天扩展；正整数表示单侧扩展天数（上限 {@link #MAX_DATE_FALLBACK_DAYS_EACH_SIDE}）
     * @return 航班列表与是否使用了日期兜底
     */
    public FlightSearchResult searchFlights(
        Long from,
        Long to,
        String date,
        String airlineName,
        String cabinType,
        Long departureCityId,
        Long arriveCityId,
        String departDate,
        Long departureAirportId,
        Long arriveAirportId,
        Integer dateFlexDays
    ) {
        SearchParams p = normalizeSearchParams(
            from, to, date, departureCityId, arriveCityId, departDate, departureAirportId, arriveAirportId
        );
        boolean cols = hasFlightAirportColumns();
        StringBuilder sql = new StringBuilder(buildSearchSelectSql());
        List<Object> args = new ArrayList<>();
        appendSearchFilters(sql, args, p, airlineName, cabinType, cols);
        sql.append(" order by f.depart_time asc");
        List<Map<String, Object>> directs = jdbcTemplate.queryForList(sql.toString(), args.toArray());
        if (!shouldOfferOneStopConnections(p)) {
            return finishSearchWithOptionalDateFallback(p, directs, airlineName, cabinType, cols, dateFlexDays);
        }
        List<Map<String, Object>> hops = searchOneStopItineraries(p, airlineName, cabinType);
        if (hops.isEmpty()) {
            return finishSearchWithOptionalDateFallback(p, directs, airlineName, cabinType, cols, dateFlexDays);
        }
        List<Map<String, Object>> merged = new ArrayList<>(directs.size() + hops.size());
        merged.addAll(directs);
        merged.addAll(hops);
        return finishSearchWithOptionalDateFallback(p, merged, airlineName, cabinType, cols, dateFlexDays);
    }

    /**
     * 严格日（及可选中转）无结果时，在相同航线条件下按起飞日窗口查询直飞，并按与所选日的日历距离排序。
     */
    private FlightSearchResult finishSearchWithOptionalDateFallback(
        SearchParams p,
        List<Map<String, Object>> strictDayResults,
        String airlineName,
        String cabinType,
        boolean flightHasAirportColumns,
        Integer dateFlexDays
    ) {
        if (!strictDayResults.isEmpty()) {
            return new FlightSearchResult(strictDayResults, false);
        }
        int flexEachSide = resolveFlexDaysEachSide(dateFlexDays);
        if (flexEachSide <= 0) {
            return new FlightSearchResult(strictDayResults, false);
        }
        if (p.date() == null || p.date().isBlank()) {
            return new FlightSearchResult(strictDayResults, false);
        }
        if (!hasRouteCriteriaForDirectSearch(p)) {
            return new FlightSearchResult(strictDayResults, false);
        }
        List<Map<String, Object>> flex = searchDirectFlightsInDepartDateWindow(
            p, airlineName, cabinType, flightHasAirportColumns, flexEachSide
        );
        if (flex.isEmpty()) {
            return new FlightSearchResult(strictDayResults, false);
        }
        for (Map<String, Object> row : flex) {
            row.put("requestedDepartDateMatched", Boolean.FALSE);
        }
        return new FlightSearchResult(flex, true);
    }

    private static int resolveFlexDaysEachSide(Integer dateFlexDays) {
        if (dateFlexDays == null) {
            return DEFAULT_DATE_FALLBACK_DAYS_EACH_SIDE;
        }
        return Math.min(MAX_DATE_FALLBACK_DAYS_EACH_SIDE, Math.max(0, dateFlexDays));
    }

    private static boolean hasRouteCriteriaForDirectSearch(SearchParams p) {
        boolean depOk = p.departureAirportId() != null || p.from() != null;
        boolean arrOk = p.arriveAirportId() != null || p.to() != null;
        return depOk && arrOk;
    }

    private List<Map<String, Object>> searchDirectFlightsInDepartDateWindow(
        SearchParams p,
        String airlineName,
        String cabinType,
        boolean flightHasAirportColumns,
        int flexDaysEachSide
    ) {
        StringBuilder sql = new StringBuilder(buildSearchSelectSql());
        List<Object> args = new ArrayList<>();
        appendSearchFiltersBase(sql, args, p, airlineName, cabinType, flightHasAirportColumns);
        String center = p.date().trim();
        sql.append(" and date(f.depart_time) between date_sub(?, interval ? day) and date_add(?, interval ? day)");
        args.add(center);
        args.add(flexDaysEachSide);
        args.add(center);
        args.add(flexDaysEachSide);
        sql.append(" and f.depart_time >= now()");
        sql.append(" order by abs(datediff(date(f.depart_time), ?)), f.depart_time asc");
        args.add(center);
        sql.append(" limit 80");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    /**
     * 仅「城市↔城市」且未指定起降机场时，附带一次中转（同日、枢纽城市衔接）方案，便于接近航司官网列表效果。
     */
    private static boolean shouldOfferOneStopConnections(SearchParams p) {
        return p.departureAirportId() == null && p.arriveAirportId() == null
            && p.from() != null && p.to() != null
            && !p.from().equals(p.to())
            && p.date() != null && !p.date().isBlank();
    }

    /**
     * 两段航班：首段出发城市 = 搜索出发，末段到达城市 = 搜索到达，中段城市为枢纽；衔接至少 45 分钟，且两段同日。
     */
    private List<Map<String, Object>> searchOneStopItineraries(SearchParams p, String airlineName, String cabinType) {
        StringBuilder sql = new StringBuilder(
            "select "
                + "'ONE_STOP' as itineraryType, "
                + "concat(f1.flight_id, '-', f2.flight_id) as itineraryId, "
                + "f1.flight_id as leg1Id, "
                + "f2.flight_id as leg2Id, "
                + "concat(f1.flight_no, ' / ', f2.flight_no) as flightNo, "
                + "co1.city_name as fromCity, "
                + "co2.city_name as toCity, "
                + "ch.city_name as transferCity, "
                + "f1.departure_city_id as fromId, "
                + "f2.arrive_city_id as toId, "
                + "f1.depart_time as departTime, "
                + "f2.arrive_time as arriveTime, "
                + "f1.airline_name as airlineName, "
                + "f1.airline_logo as airlineLogo, "
                + "(coalesce(f1.base_price,0)+coalesce(f1.fuel_fee,0)+coalesce(f1.airport_fee,0) "
                + "+ coalesce(f2.base_price,0)+coalesce(f2.fuel_fee,0)+coalesce(f2.airport_fee,0)) as price, "
                + "least("
                + "greatest(180 - (select count(1) from t_seat_hold sh where sh.flight_id=f1.flight_id and sh.status in ('HELD','CONFIRMED')),0), "
                + "greatest(180 - (select count(1) from t_seat_hold sh where sh.flight_id=f2.flight_id and sh.status in ('HELD','CONFIRMED')),0)"
                + ") as seats, "
                + "f1.base_price as leg1BasePrice, f1.fuel_fee as leg1FuelFee, f1.airport_fee as leg1AirportFee, "
                + "f2.base_price as leg2BasePrice, f2.fuel_fee as leg2FuelFee, f2.airport_fee as leg2AirportFee "
                + "from t_flight f1 "
                + "join t_flight f2 on f1.arrive_city_id = f2.departure_city_id "
                + "and f1.arrive_city_id <> f2.arrive_city_id "
                + "and f1.departure_city_id <> f2.arrive_city_id "
                + "and f2.depart_time > date_add(f1.arrive_time, interval 45 minute) "
                + "and date(f1.depart_time) = date(f2.depart_time) "
                + "join t_city co1 on co1.city_id = f1.departure_city_id "
                + "join t_city ch on ch.city_id = f1.arrive_city_id "
                + "join t_city co2 on co2.city_id = f2.arrive_city_id "
                + "where f1.status = 1 and f2.status = 1 "
                + "and f1.depart_time >= now() "
                + "and f1.departure_city_id = ? and f2.arrive_city_id = ? "
                + "and date(f1.depart_time) = ? "
        );
        List<Object> args = new ArrayList<>();
        args.add(p.from());
        args.add(p.to());
        args.add(p.date().trim());
        if (airlineName != null && !airlineName.isBlank()) {
            String like = "%" + airlineName.trim() + "%";
            sql.append(" and f1.airline_name like ? and f2.airline_name like ? ");
            args.add(like);
            args.add(like);
        }
        if (cabinType != null && !cabinType.isBlank()) {
            appendCabinJsonContainsAny(sql, args, "f1.cabin_types", cabinType.trim());
            appendCabinJsonContainsAny(sql, args, "f2.cabin_types", cabinType.trim());
        }
        sql.append(" order by price asc limit 30");
        List<Map<String, Object>> raw = jdbcTemplate.queryForList(sql.toString(), args.toArray());
        List<Map<String, Object>> out = new ArrayList<>(raw.size());
        for (Map<String, Object> row : raw) {
            out.add(wrapOneStopRow(row));
        }
        return out;
    }

    private static Map<String, Object> wrapOneStopRow(Map<String, Object> row) {
        Map<String, Object> m = new LinkedHashMap<>(row);
        Object l1 = row.get("leg1Id");
        Object l2 = row.get("leg2Id");
        List<Map<String, Object>> legs = new ArrayList<>(2);
        Map<String, Object> leg1 = new LinkedHashMap<>();
        leg1.put("id", l1);
        leg1.put("flightNo", extractFirstFlightNo(String.valueOf(row.getOrDefault("flightNo", ""))));
        leg1.put("departTime", row.get("departTime"));
        leg1.put("fromCity", row.get("fromCity"));
        leg1.put("toCity", row.get("transferCity"));
        Map<String, Object> leg2 = new LinkedHashMap<>();
        leg2.put("id", l2);
        leg2.put("flightNo", extractSecondFlightNo(String.valueOf(row.getOrDefault("flightNo", ""))));
        leg2.put("arriveTime", row.get("arriveTime"));
        leg2.put("fromCity", row.get("transferCity"));
        leg2.put("toCity", row.get("toCity"));
        legs.add(leg1);
        legs.add(leg2);
        m.put("legs", legs);
        return m;
    }

    private static String extractFirstFlightNo(String combined) {
        int i = combined.indexOf(" / ");
        return i > 0 ? combined.substring(0, i).trim() : combined.trim();
    }

    private static String extractSecondFlightNo(String combined) {
        int i = combined.indexOf(" / ");
        return i > 0 ? combined.substring(i + 3).trim() : "";
    }

    /**
     * 用户端单航班可用性与价格（查）：一行汇总 base/fuel/airport 及按锁座估算的剩余可售座位数。
     *
     * @param flightId 航班主键
     * @return 含 id、price、seats 等字段的 Map；无匹配或未启用航班时由 {@code queryForMap} 抛错
     */
    public Map<String, Object> getFlightAvailability(long flightId) {
        return jdbcTemplate.queryForMap(
            "select "
                + "flight_id as id, "
                + "base_price as basePrice, "
                + "fuel_fee as fuelFee, "
                + "airport_fee as airportFee, "
                + "(base_price + fuel_fee + airport_fee) as price, "
                + "greatest(180 - ("
                + "  select count(1) from t_seat_hold sh "
                + "  where sh.flight_id = t_flight.flight_id and sh.status in ('HELD','CONFIRMED')"
                + "), 0) as seats "
                + "from t_flight where flight_id = ? and status = 1 and depart_time >= now()",
            flightId
        );
    }

    /**
     * 用户端航班动态列表（查）：准点率区间映射为中文状态文案。
     *
     * @param flightNo 航班号模糊，可选
     * @param date     起飞日期，可选
     * @return 动态行列表
     */
    public List<Map<String, Object>> listFlightStatus(String flightNo, String date) {
        StringBuilder sql = new StringBuilder(buildStatusSelectSql());
        List<Object> args = new ArrayList<>();
        if (flightNo != null && !flightNo.isBlank()) {
            sql.append(" and f.flight_no like ?");
            args.add("%" + flightNo.trim().toUpperCase() + "%");
        }
        if (date != null && !date.isBlank()) {
            sql.append(" and date(f.depart_time) = ?");
            args.add(date.trim());
        }
        sql.append(" order by f.depart_time asc");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    /**
     * 归一化搜索参数：合并两套城市 ID 与日期别名。
     */
    private static SearchParams normalizeSearchParams(
        Long from,
        Long to,
        String date,
        Long departureCityId,
        Long arriveCityId,
        String departDate,
        Long departureAirportId,
        Long arriveAirportId
    ) {
        Long effectiveFrom = from != null ? from : departureCityId;
        Long effectiveTo = to != null ? to : arriveCityId;
        String effectiveDate = (date != null && !date.isBlank()) ? date : departDate;
        Long depAp = departureAirportId != null && departureAirportId > 0 ? departureAirportId : null;
        Long arrAp = arriveAirportId != null && arriveAirportId > 0 ? arriveAirportId : null;
        return new SearchParams(effectiveFrom, effectiveTo, effectiveDate, depAp, arrAp);
    }

    /**
     * 构建搜索主 SELECT（含 join、余座估算子查询），不含动态 WHERE。
     */
    private static String buildSearchSelectSql() {
        return "select "
            + "f.flight_id as id, "
            + "'DIRECT' as itineraryType, "
            + "null as itineraryId, "
            + "f.flight_no as flightNo, "
            + "f.departure_city_id as fromId, "
            + "f.arrive_city_id as toId, "
            + "c1.city_name as fromCity, "
            + "c2.city_name as toCity, "
            + "f.airline_name as airlineName, "
            + "f.airline_logo as airlineLogo, "
            + "f.depart_time as departTime, "
            + "f.arrive_time as arriveTime, "
            + "f.flight_duration as flightDuration, "
            + "f.base_price as basePrice, "
            + "f.fuel_fee as fuelFee, "
            + "f.airport_fee as airportFee, "
            + "(f.base_price + f.fuel_fee + f.airport_fee) as price, "
            + "greatest(180 - ("
            + "  select count(1) from t_seat_hold sh "
            + "  where sh.flight_id = f.flight_id and sh.status in ('HELD','CONFIRMED')"
            + "), 0) as seats "
            + "from t_flight f "
            + "join t_city c1 on c1.city_id = f.departure_city_id "
            + "join t_city c2 on c2.city_id = f.arrive_city_id "
            + "where f.status = 1 and f.depart_time >= now()";
    }

    /**
     * 追加搜索 WHERE 片段及对应绑定参数。
     */
    private static void appendSearchFilters(
        StringBuilder sql,
        List<Object> args,
        SearchParams p,
        String airlineName,
        String cabinType,
        boolean flightHasAirportColumns
    ) {
        appendSearchFiltersBase(sql, args, p, airlineName, cabinType, flightHasAirportColumns);
        if (p.date() != null && !p.date().isBlank()) {
            sql.append(" and date(f.depart_time) = ?");
            args.add(p.date());
        }
    }

    /** 航线、航司、舱位等条件，不含起飞日过滤（供严格日与邻近日期窗口复用）。 */
    private static void appendSearchFiltersBase(
        StringBuilder sql,
        List<Object> args,
        SearchParams p,
        String airlineName,
        String cabinType,
        boolean flightHasAirportColumns
    ) {
        if (p.departureAirportId() != null) {
            sql.append(" and f.departure_city_id = (select city_id from t_airport where airport_id = ? and status = 1)");
            args.add(p.departureAirportId());
            if (flightHasAirportColumns) {
                sql.append(" and (f.departure_airport_id is null or f.departure_airport_id = ?)");
                args.add(p.departureAirportId());
            }
        } else if (p.from() != null) {
            sql.append(" and f.departure_city_id = ?");
            args.add(p.from());
        }
        if (p.arriveAirportId() != null) {
            sql.append(" and f.arrive_city_id = (select city_id from t_airport where airport_id = ? and status = 1)");
            args.add(p.arriveAirportId());
            if (flightHasAirportColumns) {
                sql.append(" and (f.arrive_airport_id is null or f.arrive_airport_id = ?)");
                args.add(p.arriveAirportId());
            }
        } else if (p.to() != null) {
            sql.append(" and f.arrive_city_id = ?");
            args.add(p.to());
        }
        if (airlineName != null && !airlineName.isBlank()) {
            sql.append(" and f.airline_name like ?");
            args.add("%" + airlineName.trim() + "%");
        }
        if (cabinType != null && !cabinType.isBlank()) {
            appendCabinJsonContainsAny(sql, args, "f.cabin_types", cabinType.trim());
        }
    }

    /**
     * 舱位筛选：{@code t_flight.cabin_types} 在库中既有英文枚举（如 {@code ECONOMY}）也有中文（如 {@code 经济舱}），
     * 用 OR 包住 MySQL {@code json_contains}，避免前端传 {@code ECONOMY} 时与种子数据不一致导致永远无结果。
     */
    private static void appendCabinJsonContainsAny(
        StringBuilder sql,
        List<Object> args,
        String cabinColumnExpr,
        String rawCabin
    ) {
        List<String> tokens = cabinJsonTokensForFilter(rawCabin);
        sql.append(" and (");
        for (int i = 0; i < tokens.size(); i++) {
            if (i > 0) {
                sql.append(" or ");
            }
            sql.append("json_contains(").append(cabinColumnExpr).append(", json_quote(?))");
            args.add(tokens.get(i));
        }
        sql.append(")");
    }

    private static List<String> cabinJsonTokensForFilter(String raw) {
        String u = raw.toUpperCase(Locale.ROOT);
        return switch (u) {
            case "ECONOMY" -> List.of("ECONOMY", "经济舱");
            case "BUSINESS" -> List.of("BUSINESS", "商务舱");
            case "FIRST" -> List.of("FIRST", "头等舱");
            default -> List.of(raw);
        };
    }

    /** 内部使用的归一化搜索条件（出发/到达/日期及可选机场粒度）。 */
    private record SearchParams(Long from, Long to, String date, Long departureAirportId, Long arriveAirportId) {
    }

    /**
     * 构建航班动态查询的固定 SELECT 段（含 join 与准点率 CASE），不含可选过滤条件。
     */
    private static String buildStatusSelectSql() {
        return "select "
            + "f.flight_id as id, "
            + "f.flight_no as flightNo, "
            + "c1.city_name as fromCity, "
            + "c2.city_name as toCity, "
            + "f.depart_time as departTime, "
            + "f.arrive_time as arriveTime, "
            + "f.punctuality as punctuality, "
            + "case when f.punctuality >= 85 then '准点' when f.punctuality >= 70 then '小幅延误' else '延误' end as status "
            + "from t_flight f "
            + "join t_city c1 on c1.city_id = f.departure_city_id "
            + "join t_city c2 on c2.city_id = f.arrive_city_id "
            + "where f.status = 1 and f.depart_time >= now()";
    }
}
