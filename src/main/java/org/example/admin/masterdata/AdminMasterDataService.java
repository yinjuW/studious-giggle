package org.example.admin.masterdata;

import org.example.admin.masterdata.dto.AirportUpsertRequest;
import org.example.admin.masterdata.dto.CityUpsertRequest;
import org.example.admin.masterdata.dto.CityImageUpsertRequest;
import org.example.admin.masterdata.dto.FlightUpsertRequest;
import org.example.admin.support.JdbcSchemaDdl;
import org.example.common.BusinessException;
import org.example.flight.checkin.CheckinWindowPolicy;
import org.example.flight.checkin.CheckinWindowPolicy.CheckinOverride;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * 管理端主数据：城市、城市图片、机场、航班及航班座位概览查询。
 * <p>
 * 从 {@link org.example.admin.AdminService} 拆出，使城市/机场/航班等主数据读写与订单域（{@link org.example.admin.commerce.AdminCommerceService}）边界清晰，
 * 便于以稳定 ID 的 REST 接口供交易域引用并降低循环依赖。
 */
@Service
public class AdminMasterDataService {
    private final JdbcTemplate jdbcTemplate;

    public AdminMasterDataService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // ==================== 城市管理 ====================

    /**
     * 查询城市列表（支持城市名称/城市编码模糊匹配）。
     *
     * @param cityName 城市名称（可选，支持模糊查询）
     * @param cityCode 城市编码（可选，支持模糊查询）
     * @return 城市列表，每行以 Map 形式返回（包含 id/cityName/cityCode/airports/createTime 等字段）
     */
    public List<Map<String, Object>> listCities(String cityName, String cityCode) {
        StringBuilder sql = new StringBuilder(cityListSelectColumns() + CITY_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendCityListPredicates(sql, args, cityName, cityCode);
        sql.append(" order by city_id desc");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    public Map<String, Object> listCitiesPaged(String cityName, String cityCode, Integer page, Integer size) {
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 200);
        StringBuilder fromWhere = new StringBuilder(CITY_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendCityListPredicates(fromWhere, args, cityName, cityCode);
        Long total = jdbcTemplate.queryForObject("select count(*)" + fromWhere, Long.class, args.toArray());
        if (total == null) {
            total = 0L;
        }
        long offset = (long) (p - 1) * s;
        String dataSql = cityListSelectColumns() + fromWhere + " order by city_id desc limit " + s + " offset " + offset;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(dataSql, args.toArray());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", rows);
        out.put("total", total);
        return out;
    }

    private static final String CITY_LIST_FROM = "from t_city where 1=1";

    /** 与 {@code trip_lite.t_city} 等带省名/经纬度列的库表对齐 */
    private String cityListSelectColumns() {
        String base = "select city_id as id, city_name as cityName, city_code as cityCode, "
            + "airport_list as airports, create_time as createTime";
        if (JdbcSchemaDdl.hasColumn(jdbcTemplate, "t_city", "province_name")) {
            base += ", province_name as provinceName, is_capital as isCapital, longitude as longitude, latitude as latitude";
        }
        return base + " ";
    }

    private static void appendCityListPredicates(StringBuilder sql, List<Object> args, String cityName, String cityCode) {
        if (cityName != null && !cityName.isBlank()) {
            sql.append(" and city_name like ?");
            args.add("%" + cityName.trim() + "%");
        }
        if (cityCode != null && !cityCode.isBlank()) {
            sql.append(" and city_code like ?");
            args.add("%" + cityCode.trim() + "%");
        }
    }

    /**
     * 查询单个城市详情。
     *
     * @param cityId 城市 ID
     * @return 城市详情 Map（包含 city_id/city_name/city_code/airport_list/create_time 等字段）
     * @throws BusinessException 当城市不存在时抛出
     */
    public Map<String, Object> getCity(long cityId) {
        try {
            return jdbcTemplate.queryForMap(
                cityListSelectColumns() + "from t_city where city_id = ?",
                cityId
            );
        } catch (Exception e) {
            throw new BusinessException("城市不存在");
        }
    }

    @Transactional
    /**
     * 创建城市基础数据（含省名、省会标记、经纬度等与 {@code t_city} 对齐的字段）。
     */
    public void createCity(CityUpsertRequest body) {
        String cityName = str(body.cityName());
        String cityCode = str(body.cityCode());
        String airportsJson = str(body.airports());
        requireText(cityName, "城市名称不能为空");
        requireText(cityCode, "城市编码不能为空");
        String json = normalizeAirportJson(airportsJson);
        if (JdbcSchemaDdl.hasColumn(jdbcTemplate, "t_city", "province_name")) {
            String provinceName = str(body.provinceName());
            requireText(provinceName, "省份/地区名称不能为空");
            int isCapital = body.isCapital() != null && body.isCapital() ? 1 : 0;
            jdbcTemplate.update(
                "insert into t_city(city_name, city_code, province_name, is_capital, airport_list, longitude, latitude, create_time) "
                    + "values (?,?,?,?,?,?,?,now())",
                cityName.trim(),
                cityCode.trim().toUpperCase(),
                provinceName.trim(),
                isCapital,
                json,
                body.longitude(),
                body.latitude()
            );
        } else {
            jdbcTemplate.update(
                "insert into t_city(city_name, city_code, airport_list, create_time) values (?,?,?,now())",
                cityName.trim(), cityCode.trim().toUpperCase(), json
            );
        }
    }

    @Transactional
    /**
     * 更新城市基础数据。
     */
    public void updateCity(long cityId, CityUpsertRequest body) {
        String cityName = str(body.cityName());
        String cityCode = str(body.cityCode());
        String airportsJson = str(body.airports());
        requireText(cityName, "城市名称不能为空");
        requireText(cityCode, "城市编码不能为空");
        String json = normalizeAirportJson(airportsJson);
        int n;
        if (JdbcSchemaDdl.hasColumn(jdbcTemplate, "t_city", "province_name")) {
            String provinceName = str(body.provinceName());
            requireText(provinceName, "省份/地区名称不能为空");
            int isCapital = body.isCapital() != null && body.isCapital() ? 1 : 0;
            n = jdbcTemplate.update(
                "update t_city set city_name=?, city_code=?, province_name=?, is_capital=?, airport_list=?, longitude=?, latitude=? where city_id=?",
                cityName.trim(),
                cityCode.trim().toUpperCase(),
                provinceName.trim(),
                isCapital,
                json,
                body.longitude(),
                body.latitude(),
                cityId
            );
        } else {
            n = jdbcTemplate.update(
                "update t_city set city_name=?, city_code=?, airport_list=? where city_id=?",
                cityName.trim(), cityCode.trim().toUpperCase(), json, cityId
            );
        }
        if (n == 0) {
            throw new BusinessException("城市不存在");
        }
    }

    @Transactional
    /**
     * 删除城市基础数据（前置校验：城市是否有关联航班或酒店）。
     *
     * @param cityId 城市 ID
     * @throws BusinessException 当城市存在关联数据或城市不存在时抛出
     */
    public void deleteCity(long cityId) {
        Long c = jdbcTemplate.queryForObject(
            "select count(*) from t_flight where departure_city_id=? or arrive_city_id=?",
            Long.class, cityId, cityId
        );
        if (c != null && c > 0) {
            throw new BusinessException("存在关联航班，无法删除");
        }
        Long h = jdbcTemplate.queryForObject(
            "select count(*) from t_hotel where city_id=?",
            Long.class, cityId
        );
        if (h != null && h > 0) {
            throw new BusinessException("存在关联酒店，无法删除");
        }
        Long a = jdbcTemplate.queryForObject(
            "select count(*) from t_airport where city_id=?",
            Long.class, cityId
        );
        if (a != null && a > 0) {
            throw new BusinessException("该城市关联有机场，不可删除");
        }
        int n = jdbcTemplate.update("delete from t_city where city_id=?", cityId);
        if (n == 0) {
            throw new BusinessException("城市不存在");
        }
    }

    // ==================== 城市图片管理 ====================

    /**
     * 城市风景图列表（可选按城市筛选），数据来自 {@code t_city_image}。
     */
    public List<Map<String, Object>> listCityImages(Long cityId) {
        StringBuilder sql = new StringBuilder(CITY_IMAGE_LIST_SELECT + CITY_IMAGE_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendCityImageListPredicates(sql, args, cityId);
        sql.append(" order by i.city_id asc, i.is_main desc, i.sort asc, i.image_id desc");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    public Map<String, Object> listCityImagesPaged(Long cityId, Integer page, Integer size) {
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 20 : Math.min(size, 200);
        StringBuilder fromWhere = new StringBuilder(CITY_IMAGE_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendCityImageListPredicates(fromWhere, args, cityId);
        Long total = jdbcTemplate.queryForObject("select count(*)" + fromWhere, Long.class, args.toArray());
        if (total == null) {
            total = 0L;
        }
        long offset = (long) (p - 1) * s;
        String dataSql = CITY_IMAGE_LIST_SELECT + fromWhere
            + " order by i.city_id asc, i.is_main desc, i.sort asc, i.image_id desc limit " + s + " offset " + offset;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(dataSql, args.toArray());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", rows);
        out.put("total", total);
        return out;
    }

    private static final String CITY_IMAGE_LIST_SELECT =
        "select i.image_id as id, i.city_id as cityId, c.city_name as cityName, "
            + "i.title, i.image_url as imageUrl, i.source_type as sourceType, "
            + "i.is_main as isMain, i.sort, i.status, i.create_time as createTime, i.update_time as updateTime ";

    private static final String CITY_IMAGE_LIST_FROM =
        "from t_city_image i join t_city c on c.city_id = i.city_id where 1=1";

    private static void appendCityImageListPredicates(StringBuilder sql, List<Object> args, Long cityId) {
        if (cityId != null) {
            sql.append(" and i.city_id = ?");
            args.add(cityId);
        }
    }

    @Transactional
    public long createCityImage(CityImageUpsertRequest body) {
        if (body.cityId() == null) {
            throw new BusinessException("城市不能为空");
        }
        long cityId = body.cityId();
        Long cityExists = jdbcTemplate.queryForObject("select count(*) from t_city where city_id=?", Long.class, cityId);
        if (cityExists == null || cityExists == 0) {
            throw new BusinessException("城市不存在");
        }
        String title = str(body.title());
        String imageUrl = str(body.imageUrl());
        requireText(imageUrl, "图片地址不能为空");
        String sourceType = str(body.sourceType());
        if (sourceType.isBlank()) {
            sourceType = "CITY";
        }
        int sort = body.sort() != null ? body.sort() : 0;
        boolean isMain = Boolean.TRUE.equals(body.isMain());
        int status = (body.status() != null && !body.status()) ? 0 : 1;
        if (isMain) {
            jdbcTemplate.update("update t_city_image set is_main=0 where city_id=?", cityId);
        }
        jdbcTemplate.update(
            "insert into t_city_image(city_id,title,image_url,source_type,is_main,sort,status,create_time,update_time) "
                + "values(?,?,?,?,?,?,?,now(),now())",
            cityId, title, imageUrl, sourceType, isMain ? 1 : 0, sort, status
        );
        Long id = jdbcTemplate.queryForObject("select last_insert_id()", Long.class);
        return id == null ? 0L : id;
    }

    @Transactional
    public void updateCityImage(long imageId, CityImageUpsertRequest body) {
        Map<String, Object> old;
        try {
            old = jdbcTemplate.queryForMap(
                "select city_id as cityId from t_city_image where image_id=?",
                imageId
            );
        } catch (Exception e) {
            throw new BusinessException("图片记录不存在");
        }
        long cityId = ((Number) old.get("cityId")).longValue();
        String title = str(body.title());
        String imageUrl = str(body.imageUrl());
        requireText(imageUrl, "图片地址不能为空");
        String sourceType = str(body.sourceType());
        if (sourceType.isBlank()) {
            sourceType = "CITY";
        }
        int sort = body.sort() != null ? body.sort() : 0;
        boolean isMain = Boolean.TRUE.equals(body.isMain());
        int status = (body.status() != null && !body.status()) ? 0 : 1;
        if (isMain) {
            jdbcTemplate.update("update t_city_image set is_main=0 where city_id=? and image_id<>?", cityId, imageId);
        }
        int n = jdbcTemplate.update(
            "update t_city_image set title=?, image_url=?, source_type=?, is_main=?, sort=?, status=?, update_time=now() "
                + "where image_id=?",
            title, imageUrl, sourceType, isMain ? 1 : 0, sort, status, imageId
        );
        if (n == 0) {
            throw new BusinessException("图片记录不存在");
        }
    }

    @Transactional
    public void deleteCityImage(long imageId) {
        int n = jdbcTemplate.update("delete from t_city_image where image_id=?", imageId);
        if (n == 0) {
            throw new BusinessException("图片记录不存在");
        }
    }

    @Transactional
    public void setCityImageMain(long imageId) {
        Map<String, Object> row;
        try {
            row = jdbcTemplate.queryForMap("select city_id as cityId from t_city_image where image_id=? and status=1", imageId);
        } catch (Exception e) {
            throw new BusinessException("图片记录不存在");
        }
        long cityId = ((Number) row.get("cityId")).longValue();
        jdbcTemplate.update("update t_city_image set is_main=0 where city_id=?", cityId);
        jdbcTemplate.update("update t_city_image set is_main=1, update_time=now() where image_id=?", imageId);
    }

    // ==================== 机场管理 ====================

    public List<Map<String, Object>> listAirports(Long cityId, String airportType, String status, String keyword) {
        StringBuilder sql = new StringBuilder(AIRPORT_LIST_SELECT + AIRPORT_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendAirportListPredicates(sql, args, cityId, airportType, status, keyword);
        sql.append(" order by a.airport_id desc");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    public Map<String, Object> listAirportsPaged(
        Long cityId,
        String airportType,
        String status,
        String keyword,
        Integer page,
        Integer size
    ) {
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 200);
        StringBuilder fromWhere = new StringBuilder(AIRPORT_LIST_FROM);
        List<Object> args = new ArrayList<>();
        appendAirportListPredicates(fromWhere, args, cityId, airportType, status, keyword);
        Long total = jdbcTemplate.queryForObject("select count(*)" + fromWhere, Long.class, args.toArray());
        if (total == null) {
            total = 0L;
        }
        long offset = (long) (p - 1) * s;
        String dataSql = AIRPORT_LIST_SELECT + fromWhere + " order by a.airport_id desc limit " + s + " offset " + offset;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(dataSql, args.toArray());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", rows);
        out.put("total", total);
        return out;
    }

    private static final String AIRPORT_LIST_SELECT =
        "select a.airport_id as id, a.airport_name as airportName, a.airport_code as iataCode, "
            + "a.city_id as cityId, "
            + "coalesce(nullif(trim(a.province_name), ''), nullif(trim(c.province_name), ''), '') as provinceName, "
            + "coalesce(nullif(trim(a.city_name), ''), c.city_name, '') as cityName, "
            + "coalesce(a.airport_type, '民用机场') as airportType, "
            + "case when a.status = 1 then 'ENABLED' else 'DISABLED' end as status, "
            + "coalesce(a.remark, '') as remark, a.create_time as createTime, a.update_time as updateTime ";

    private static final String AIRPORT_LIST_FROM =
        "from t_airport a join t_city c on c.city_id = a.city_id where 1=1";

    private static void appendAirportListPredicates(
        StringBuilder sql,
        List<Object> args,
        Long cityId,
        String airportType,
        String status,
        String keyword
    ) {
        if (cityId != null) {
            sql.append(" and a.city_id = ?");
            args.add(cityId);
        }
        if (airportType != null && !airportType.isBlank()) {
            sql.append(" and a.airport_type = ?");
            args.add(airportType.trim());
        }
        if (status != null && !status.isBlank()) {
            if ("ENABLED".equalsIgnoreCase(status)) {
                sql.append(" and a.status = 1");
            } else if ("DISABLED".equalsIgnoreCase(status)) {
                sql.append(" and a.status = 0");
            }
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" and (a.airport_name like ? or a.airport_code like ?)");
            String kw = "%" + keyword.trim() + "%";
            args.add(kw);
            args.add(kw);
        }
    }

    @Transactional
    public long createAirport(AirportUpsertRequest body) {
        String airportName = str(body.airportName());
        String iataCode = str(body.iataCode()).toUpperCase();
        if (body.cityId() == null) {
            throw new BusinessException("所属城市不能为空");
        }
        long cityId = body.cityId();
        String airportType = str(body.airportType());
        String remark = str(body.remark());
        requireText(airportName, "机场名称不能为空");
        requireText(iataCode, "IATA 三字码不能为空");
        if (iataCode.length() != 3) {
            throw new BusinessException("IATA 三字码必须为3位");
        }
        Long cityExists = jdbcTemplate.queryForObject("select count(*) from t_city where city_id=?", Long.class, cityId);
        if (cityExists == null || cityExists == 0) {
            throw new BusinessException("所属城市不存在");
        }
        Long codeExists = jdbcTemplate.queryForObject("select count(*) from t_airport where airport_code=?", Long.class, iataCode);
        if (codeExists != null && codeExists > 0) {
            throw new BusinessException("IATA 三字码已存在");
        }
        String type = airportType.isBlank() ? "民用机场" : airportType;
        String remarkVal = remark.isBlank() ? null : remark;
        if (JdbcSchemaDdl.hasColumn(jdbcTemplate, "t_airport", "province_name")) {
            Map<String, Object> cityRow = jdbcTemplate.queryForMap(
                "select coalesce(province_name, '') as provinceName, city_name as cityName from t_city where city_id = ?",
                cityId
            );
            String cityName = str(body.airportCityName());
            if (cityName.isEmpty()) {
                cityName = str(cityRow.get("cityName"));
            }
            requireText(cityName, "城市数据缺少名称，无法写入机场");
            String provinceName = str(body.provinceName());
            if (provinceName.isEmpty()) {
                provinceName = str(cityRow.get("provinceName"));
            }
            jdbcTemplate.update(
                "insert into t_airport(airport_name, airport_code, city_id, province_name, city_name, airport_type, status, remark, create_time, update_time) "
                    + "values (?,?,?,?,?,?,1,?,now(),now())",
                airportName, iataCode, cityId, provinceName, cityName, type, remarkVal
            );
        } else {
            jdbcTemplate.update(
                "insert into t_airport(airport_name, airport_code, city_id, airport_type, status, remark, create_time, update_time) "
                    + "values (?,?,?,?,1,?,now(),now())",
                airportName, iataCode, cityId, type, remarkVal
            );
        }
        Long id = jdbcTemplate.queryForObject("select last_insert_id()", Long.class);
        return id == null ? 0L : id;
    }

    @Transactional
    public void updateAirport(long airportId, AirportUpsertRequest body) {
        String airportName = str(body.airportName());
        if (body.cityId() == null) {
            throw new BusinessException("所属城市不能为空");
        }
        long cityId = body.cityId();
        String airportType = str(body.airportType());
        String status = str(body.status());
        String remark = str(body.remark());
        requireText(airportName, "机场名称不能为空");
        Long cityExists = jdbcTemplate.queryForObject("select count(*) from t_city where city_id=?", Long.class, cityId);
        if (cityExists == null || cityExists == 0) {
            throw new BusinessException("所属城市不存在");
        }
        int st = "DISABLED".equalsIgnoreCase(status) ? 0 : 1;
        String type = airportType.isBlank() ? "民用机场" : airportType;
        String remarkVal = remark.isBlank() ? null : remark;
        int n;
        if (JdbcSchemaDdl.hasColumn(jdbcTemplate, "t_airport", "province_name")) {
            Map<String, Object> cityRow = jdbcTemplate.queryForMap(
                "select coalesce(province_name, '') as provinceName, city_name as cityName from t_city where city_id = ?",
                cityId
            );
            String cityName = str(body.airportCityName());
            if (cityName.isEmpty()) {
                cityName = str(cityRow.get("cityName"));
            }
            requireText(cityName, "城市数据缺少名称，无法写入机场");
            String provinceName = str(body.provinceName());
            if (provinceName.isEmpty()) {
                provinceName = str(cityRow.get("provinceName"));
            }
            n = jdbcTemplate.update(
                "update t_airport set airport_name=?, city_id=?, province_name=?, city_name=?, airport_type=?, status=?, remark=?, update_time=now() where airport_id=?",
                airportName, cityId, provinceName, cityName, type, st, remarkVal, airportId
            );
        } else {
            n = jdbcTemplate.update(
                "update t_airport set airport_name=?, city_id=?, airport_type=?, status=?, remark=?, update_time=now() where airport_id=?",
                airportName, cityId, type, st, remarkVal, airportId
            );
        }
        if (n == 0) {
            throw new BusinessException("机场不存在");
        }
    }

    @Transactional
    public void deleteAirport(long airportId) {
        Long refCount = 0L;
        if (JdbcSchemaDdl.hasColumn(jdbcTemplate, "t_flight", "departure_airport_id")
            && JdbcSchemaDdl.hasColumn(jdbcTemplate, "t_flight", "arrive_airport_id")) {
            refCount = jdbcTemplate.queryForObject(
                "select count(*) from t_flight where departure_airport_id=? or arrive_airport_id=?",
                Long.class,
                airportId,
                airportId
            );
        }
        if (refCount != null && refCount > 0) {
            throw new BusinessException("该机场已关联航班，不可删除");
        }
        int n = jdbcTemplate.update("delete from t_airport where airport_id=?", airportId);
        if (n == 0) {
            throw new BusinessException("机场不存在");
        }
    }

    @Transactional
    public void setAirportStatus(long airportId, String status) {
        int st = "ENABLED".equalsIgnoreCase(status) ? 1 : 0;
        int n = jdbcTemplate.update("update t_airport set status=?, update_time=now() where airport_id=?", st, airportId);
        if (n == 0) {
            throw new BusinessException("机场不存在");
        }
    }

    // ==================== 航班管理 ====================

    /**
     * 管理端分页查询航班列表（查）。
     * <p>
     * 支持航班号模糊、出发/到达城市 ID 或城市名模糊、起飞日期、状态（NORMAL/CANCELLED/DELAYED 与库字段映射）及分页；返回当前页数据与总条数。
     *
     * @param flightNo 航班号（可选，模糊匹配）
     * @param departureCityId 出发城市 ID（可选，精确匹配）
     * @param arrivalCityId 到达城市 ID（可选，精确匹配）
     * @param departureCityName 出发城市名称（可选，模糊匹配）
     * @param arrivalCityName 到达城市名称（可选，模糊匹配）
     * @param date 日期（可选，匹配 depart_time 的日期）
     * @param status 状态（可选，CANCELLED/NORMAL/DELAYED 等）
     * @param page 页码，从 1 开始；空或非法时按 1
     * @param size 每页条数；空或非法时按 10，最大 200
     * @return Map：{@code list} 为当前页数据，{@code total} 为满足条件的总行数
     */
    public Map<String, Object> listFlights(String flightNo,
                                           Long departureCityId,
                                           Long arrivalCityId,
                                           String departureCityName,
                                           String arrivalCityName,
                                           String date,
                                           String status,
                                           Integer page,
                                           Integer size) {
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : Math.min(size, 200);

        String fromWhere =
            "from t_flight f "
                + "join t_city c1 on c1.city_id = f.departure_city_id "
                + "join t_city c2 on c2.city_id = f.arrive_city_id "
                + "left join t_airport a1 on a1.airport_id = f.departure_airport_id "
                + "left join t_airport a2 on a2.airport_id = f.arrive_airport_id "
                + "where 1=1";
        StringBuilder filters = new StringBuilder();
        List<Object> args = new ArrayList<>();
        if (flightNo != null && !flightNo.isBlank()) {
            filters.append(" and f.flight_no like ?");
            args.add("%" + flightNo.trim() + "%");
        }
        if (departureCityId != null) {
            filters.append(" and f.departure_city_id = ?");
            args.add(departureCityId);
        }
        if (arrivalCityId != null) {
            filters.append(" and f.arrive_city_id = ?");
            args.add(arrivalCityId);
        }
        if (departureCityName != null && !departureCityName.isBlank()) {
            filters.append(" and c1.city_name like ?");
            args.add("%" + departureCityName.trim() + "%");
        }
        if (arrivalCityName != null && !arrivalCityName.isBlank()) {
            filters.append(" and c2.city_name like ?");
            args.add("%" + arrivalCityName.trim() + "%");
        }
        if (date != null && !date.isBlank()) {
            filters.append(" and date(f.depart_time) = ?");
            args.add(date.trim());
        }
        if (status != null && !status.isBlank()) {
            if ("CANCELLED".equalsIgnoreCase(status)) {
                filters.append(" and f.status = 0");
            } else if ("NORMAL".equalsIgnoreCase(status) || "DELAYED".equalsIgnoreCase(status)) {
                filters.append(" and f.status = 1");
            }
        }

        String countSql = "select count(*)" + " " + fromWhere + filters;
        Long total = jdbcTemplate.queryForObject(countSql, Long.class, args.toArray());
        if (total == null) {
            total = 0L;
        }

        String selectCols =
            "select "
                + "f.flight_id as id, f.flight_no as flightNo, "
                + "coalesce(nullif(trim(f.airline_name), ''), '未命名航司') as airlineName, "
                + "coalesce(f.airline_logo, '') as airlineLogo, "
                + "coalesce(f.flight_duration, '') as flightDuration, "
                + "c1.city_name as departureCity, c2.city_name as arrivalCity, "
                + "f.departure_city_id as departureCityId, f.arrive_city_id as arrivalCityId, "
                + "f.departure_airport_id as departureAirportId, f.arrive_airport_id as arriveAirportId, "
                + "a1.airport_name as departureAirportName, a1.airport_code as departureAirportCode, "
                + "a2.airport_name as arrivalAirportName, a2.airport_code as arrivalAirportCode, "
                + "f.depart_time as departureTime, f.arrive_time as arrivalTime, "
                + "coalesce(f.total_seats, 180) as totalSeats, "
                + "(select count(*) from t_flight_order o where o.flight_id = f.flight_id and o.order_status in ('PAID','COMPLETED','CHECKED_IN')) as soldSeats, "
                + "greatest(coalesce(f.total_seats, 180) - "
                + "  (select count(*) from t_flight_order o where o.flight_id = f.flight_id and o.order_status in ('PAID','COMPLETED','CHECKED_IN')), 0) as availableSeats, "
                + "(f.base_price + f.fuel_fee + f.airport_fee) as price, "
                + "f.base_price as basePrice, f.fuel_fee as fuelFee, f.airport_fee as airportFee, "
                + "case when f.status = 1 then 'NORMAL' else 'CANCELLED' end as status, "
                + "coalesce(f.checkin_override,'AUTO') as checkinOverride ";

        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(s);
        pageArgs.add((long) (p - 1) * s);

        String dataSql = selectCols + fromWhere + filters + " order by f.depart_time desc limit ? offset ?";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(dataSql, pageArgs.toArray());
        for (Map<String, Object> row : rows) {
            enrichFlightCheckinRow(row);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", rows);
        out.put("total", total);
        return out;
    }

    /**
     * 管理端查询单个航班详情（查）：起降城市、时间、票价、状态等摘要字段。
     *
     * @param flightId 航班 ID
     * @return 航班详情 Map
     * @throws BusinessException 当航班不存在时抛出
     */
    public Map<String, Object> getFlight(long flightId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select f.flight_id as id, f.flight_no as flightNo, "
                + "coalesce(nullif(trim(f.airline_name), ''), '未命名航司') as airlineName, "
                + "coalesce(f.airline_logo, '') as airlineLogo, "
                + "coalesce(f.flight_duration, '') as flightDuration, "
                + "c1.city_name as departureCity, c2.city_name as arrivalCity, "
                + "f.departure_city_id as departureCityId, f.arrive_city_id as arrivalCityId, "
                + "f.departure_airport_id as departureAirportId, f.arrive_airport_id as arriveAirportId, "
                + "a1.airport_name as departureAirportName, a1.airport_code as departureAirportCode, "
                + "a2.airport_name as arrivalAirportName, a2.airport_code as arrivalAirportCode, "
                + "f.depart_time as departureTime, f.arrive_time as arrivalTime, "
                + "coalesce(f.total_seats, 180) as totalSeats, "
                + "(select count(*) from t_flight_order o where o.flight_id = f.flight_id and o.order_status in ('PAID','COMPLETED','CHECKED_IN')) as soldSeats, "
                + "greatest(coalesce(f.total_seats, 180) - "
                + "  (select count(*) from t_flight_order o where o.flight_id = f.flight_id and o.order_status in ('PAID','COMPLETED','CHECKED_IN')), 0) as availableSeats, "
                + "(f.base_price + f.fuel_fee + f.airport_fee) as price, "
                + "f.base_price as basePrice, f.fuel_fee as fuelFee, f.airport_fee as airportFee, "
                + "case when f.status = 1 then 'NORMAL' else 'CANCELLED' end as status, "
                + "coalesce(f.checkin_override,'AUTO') as checkinOverride "
                + "from t_flight f "
                + "join t_city c1 on c1.city_id = f.departure_city_id "
                + "join t_city c2 on c2.city_id = f.arrive_city_id "
                + "left join t_airport a1 on a1.airport_id = f.departure_airport_id "
                + "left join t_airport a2 on a2.airport_id = f.arrive_airport_id "
                + "where f.flight_id = ?",
            flightId
        );
        if (rows.isEmpty()) {
            throw new BusinessException("航班不存在");
        }
        Map<String, Object> row = rows.get(0);
        enrichFlightCheckinRow(row);
        return row;
    }

    /**
     * 管理端设置值机覆盖策略并返回最新航班摘要（含按当前时间计算后的 {@code checkinOpen}）。
     *
     * @param flightId 航班 ID
     * @param body     请求体：{@code override} 或兼容字段 {@code open}
     * @return 与 {@link #getFlight(long)} 结构一致的 Map
     */
    @Transactional
    public Map<String, Object> setFlightCheckinOverride(long flightId, Map<String, Object> body) {
        String token = parseCheckinToggleOverrideToken(body);
        if (token == null) {
            throw new BusinessException("请指定 override（AUTO、FORCE_OPEN、FORCE_CLOSED）或 open（布尔）");
        }
        CheckinOverride ov;
        try {
            ov = CheckinOverride.valueOf(token.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessException("不支持的值机策略：" + token);
        }
        int n = jdbcTemplate.update(
            "update t_flight set checkin_override=?, update_time=now() where flight_id=?",
            ov.name(),
            flightId
        );
        if (n == 0) {
            throw new BusinessException("航班不存在");
        }
        return getFlight(flightId);
    }

    private static String parseCheckinToggleOverrideToken(Map<String, Object> body) {
        if (body == null) {
            return null;
        }
        Object override = body.get("override");
        if (override != null) {
            String s = String.valueOf(override).trim();
            if (!s.isEmpty()) {
                return s;
            }
        }
        if (body.containsKey("open")) {
            Object open = body.get("open");
            if (Boolean.TRUE.equals(open)) {
                return CheckinOverride.FORCE_OPEN.name();
            }
            if (Boolean.FALSE.equals(open)) {
                return CheckinOverride.FORCE_CLOSED.name();
            }
            if (open instanceof String s && ("true".equalsIgnoreCase(s) || "1".equals(s))) {
                return CheckinOverride.FORCE_OPEN.name();
            }
            if (open instanceof String s && ("false".equalsIgnoreCase(s) || "0".equals(s))) {
                return CheckinOverride.FORCE_CLOSED.name();
            }
        }
        return null;
    }

    /**
     * 将 JDBC / 序列化后的起飞时间统一为 {@link Instant}。
     * MySQL {@code DATETIME} 在新版驱动下常为 {@link LocalDateTime}，仅处理 {@link java.sql.Timestamp} 会导致 {@code null}，
     * 进而误判「当前不可值机」。
     */
    private static Instant departureInstant(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof java.sql.Timestamp ts) {
            return ts.toInstant();
        }
        if (o instanceof java.util.Date d) {
            return d.toInstant();
        }
        if (o instanceof LocalDateTime ldt) {
            return ldt.atZone(ZoneId.systemDefault()).toInstant();
        }
        if (o instanceof String s) {
            String t = s.trim();
            if (t.isEmpty()) {
                return null;
            }
            if (t.contains(" ") && !t.contains("T")) {
                t = t.replace(' ', 'T');
            }
            ZoneId z = ZoneId.systemDefault();
            try {
                return LocalDateTime.parse(t, DateTimeFormatter.ISO_LOCAL_DATE_TIME).atZone(z).toInstant();
            } catch (DateTimeParseException e1) {
                try {
                    return LocalDateTime.parse(t, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")).atZone(z).toInstant();
                } catch (DateTimeParseException e2) {
                    return null;
                }
            }
        }
        return null;
    }

    private static void enrichFlightCheckinRow(Map<String, Object> row) {
        Instant depart = departureInstant(row.get("departureTime"));
        String raw = str(row.get("checkinOverride"));
        if (raw.isEmpty()) {
            raw = CheckinOverride.AUTO.name();
        }
        CheckinOverride ov = CheckinOverride.fromStored(raw);
        row.put("checkinOverride", ov.name());
        boolean flightCancelled = "CANCELLED".equalsIgnoreCase(str(row.get("status")));
        row.put("checkinOpen", CheckinWindowPolicy.effectiveCheckinOpen(depart, ov, Instant.now(), flightCancelled));
    }

    private static Long nullablePositiveAirportId(Long id) {
        if (id == null || id <= 0) {
            return null;
        }
        return id;
    }

    private void requireAirportBelongsToCity(long airportId, long cityId, String label) {
        Long cnt = jdbcTemplate.queryForObject(
            "select count(*) from t_airport where airport_id = ? and city_id = ? and status = 1",
            Long.class,
            airportId,
            cityId
        );
        if (cnt == null || cnt == 0) {
            throw new BusinessException(label + "不存在、已停用或与所选城市不匹配");
        }
    }

    /**
     * 管理端新建航班（增）：解析城市名写入起降城市 ID，写入 {@code base_price}/{@code fuel_fee}/{@code airport_fee} 及默认可选舱位 JSON、准点率等。
     *
     * @param body 请求体：航班号、起降城市名、起飞/到达时间、基础票价与附加费、状态等，见 {@link FlightUpsertRequest}
     * @return 新航班 {@code flight_id}；若未能取得自增主键则返回 0
     * @throws BusinessException 当必填项缺失或城市名无法解析时抛出
     */
    @Transactional
    public long createFlight(FlightUpsertRequest body) {
        String flightNo = str(body.flightNo());
        long depId = resolveCityId(str(body.departureCity()), body.departureCityId());
        long arrId = resolveCityId(str(body.arrivalCity()), body.arrivalCityId());
        String departTime = str(body.departureTime());
        String arriveTime = str(body.arrivalTime());
        requireText(flightNo, "航班号不能为空");
        requireText(departTime, "起飞时间不能为空");
        requireText(arriveTime, "到达时间不能为空");
        int status = flightStatusFromUi(str(body.status()));
        CheckinOverride checkinOv = parseUpsertCheckinOverride(body.checkinOverride());
        BigDecimal[] fare = parseFlightFareComponents(body);
        BigDecimal base = fare[0];
        BigDecimal fuel = fare[1];
        BigDecimal airport = fare[2];
        Long depAirport = nullablePositiveAirportId(body.departureAirportId());
        Long arrAirport = nullablePositiveAirportId(body.arriveAirportId());
        if (depAirport != null) {
            requireAirportBelongsToCity(depAirport, depId, "起飞机场");
        }
        if (arrAirport != null) {
            requireAirportBelongsToCity(arrAirport, arrId, "到达机场");
        }
        int totalSeats = clampFlightTotalSeats(body.totalSeats());
        String airlineName = normalizeFlightAirlineName(body.airlineName());
        String airlineLogo = trimToNull(body.airlineLogo());
        String flightDuration = trimToNull(body.flightDuration());
        String cabinJson = "[\"ECONOMY\",\"BUSINESS\"]";
        // 不写 available_seats：由库 DEFAULT 填充；业务上剩余可售一律按订单等推导（与 listFlights / updateFlight 策略一致）。
        jdbcTemplate.update(
            "insert into t_flight(flight_no, airline_name, airline_logo, departure_city_id, arrive_city_id, departure_airport_id, arrive_airport_id, "
                + "depart_time, arrive_time, flight_duration, "
                + "base_price, fuel_fee, airport_fee, punctuality, total_seats, cabin_types, status, checkin_override, create_time, update_time) "
                + "values (?,?,?,?,?,?,?,?,?,?,?,?,95.00,?,?,?,?,?,now(),now())",
            flightNo.trim(),
            airlineName,
            airlineLogo,
            depId,
            arrId,
            depAirport,
            arrAirport,
            departTime,
            arriveTime,
            flightDuration,
            base,
            fuel,
            airport,
            totalSeats,
            cabinJson,
            status,
            checkinOv.name()
        );
        Long id = jdbcTemplate.queryForObject("select last_insert_id()", Long.class);
        return id == null ? 0L : id;
    }

    /**
     * 管理端全量更新航班信息（改）：同步更新航班号、起降城市、时间、基础票价、燃油附加费、机场建设费与状态。
     * <p>
     * 不更新 {@code t_flight.available_seats}：界面与接口中的「剩余可售」由 {@code total_seats} 与订单等事实推导（与 {@link #listFlights} 一致）。
     *
     * @param flightId 待更新航班 ID
     * @param body     与新建相同的请求体字段
     * @throws BusinessException 当航班不存在、必填项缺失或城市无法解析时抛出
     */
    @Transactional
    public void updateFlight(long flightId, FlightUpsertRequest body) {
        String flightNo = str(body.flightNo());
        long depId = resolveCityId(str(body.departureCity()), body.departureCityId());
        long arrId = resolveCityId(str(body.arrivalCity()), body.arrivalCityId());
        String departTime = str(body.departureTime());
        String arriveTime = str(body.arrivalTime());
        int status = flightStatusFromUi(str(body.status()));
        requireText(flightNo, "航班号不能为空");
        List<Map<String, Object>> existingRows = jdbcTemplate.queryForList(
            "select airline_name, airline_logo, flight_duration, coalesce(total_seats,180) as total_seats from t_flight where flight_id=?",
            flightId
        );
        if (existingRows.isEmpty()) {
            throw new BusinessException("航班不存在");
        }
        Map<String, Object> cur = existingRows.get(0);
        BigDecimal[] fare = parseFlightFareComponents(body);
        BigDecimal base = fare[0];
        BigDecimal fuel = fare[1];
        BigDecimal airport = fare[2];
        Long depAirport = nullablePositiveAirportId(body.departureAirportId());
        Long arrAirport = nullablePositiveAirportId(body.arriveAirportId());
        if (depAirport != null) {
            requireAirportBelongsToCity(depAirport, depId, "起飞机场");
        }
        if (arrAirport != null) {
            requireAirportBelongsToCity(arrAirport, arrId, "到达机场");
        }
        int totalSeats = body.totalSeats() == null
            ? ((Number) cur.get("total_seats")).intValue()
            : clampFlightTotalSeats(body.totalSeats());
        long soldPaid = countFlightPaidTicketOrders(flightId);
        if (totalSeats < soldPaid) {
            throw new BusinessException("总座位数不能少于已出票订单数（PAID/COMPLETED/CHECKED_IN）：" + soldPaid);
        }
        String airlineName = body.airlineName() == null
            ? normalizeFlightAirlineName(Objects.toString(cur.get("airline_name"), ""))
            : normalizeFlightAirlineName(body.airlineName());
        String airlineLogo = body.airlineLogo() == null
            ? trimToNull(Objects.toString(cur.get("airline_logo"), ""))
            : trimToNull(body.airlineLogo());
        String flightDuration = body.flightDuration() == null
            ? trimToNull(Objects.toString(cur.get("flight_duration"), ""))
            : trimToNull(body.flightDuration());
        int n;
        String coRaw = body.checkinOverride();
        if (coRaw != null && !coRaw.isBlank()) {
            CheckinOverride checkinOv = parseUpsertCheckinOverride(coRaw);
            n = jdbcTemplate.update(
                "update t_flight set flight_no=?, airline_name=?, airline_logo=?, flight_duration=?, "
                    + "departure_city_id=?, arrive_city_id=?, departure_airport_id=?, arrive_airport_id=?, "
                    + "depart_time=?, arrive_time=?, "
                    + "base_price=?, fuel_fee=?, airport_fee=?, total_seats=?, status=?, checkin_override=?, update_time=now() where flight_id=?",
                flightNo.trim(),
                airlineName,
                airlineLogo,
                flightDuration,
                depId,
                arrId,
                depAirport,
                arrAirport,
                departTime,
                arriveTime,
                base,
                fuel,
                airport,
                totalSeats,
                status,
                checkinOv.name(),
                flightId
            );
        } else {
            n = jdbcTemplate.update(
                "update t_flight set flight_no=?, airline_name=?, airline_logo=?, flight_duration=?, "
                    + "departure_city_id=?, arrive_city_id=?, departure_airport_id=?, arrive_airport_id=?, "
                    + "depart_time=?, arrive_time=?, "
                    + "base_price=?, fuel_fee=?, airport_fee=?, total_seats=?, status=?, update_time=now() where flight_id=?",
                flightNo.trim(),
                airlineName,
                airlineLogo,
                flightDuration,
                depId,
                arrId,
                depAirport,
                arrAirport,
                departTime,
                arriveTime,
                base,
                fuel,
                airport,
                totalSeats,
                status,
                flightId
            );
        }
        if (n == 0) {
            throw new BusinessException("航班不存在");
        }
    }

    /**
     * 管理端航班动态调整并通知用户（改 + 消息）：先取旧快照，再调用 {@link #updateFlight}，对比状态与时间生成文案，
     * 对未取消且仍有效的机票订单用户写入 {@code t_user_message}（类型 {@code FLIGHT_DYNAMIC}）。
     *
     * @param flightId 航班 ID
     * @param body     含调整原因 {@code reason}（可空，空则使用默认文案）及与 {@link #updateFlight} 相同的更新字段
     */
    @Transactional
    public void updateFlightDynamicAndNotify(long flightId, FlightUpsertRequest body) {
        Map<String, Object> old = getFlight(flightId);
        updateFlight(flightId, body);
        Map<String, Object> latest = getFlight(flightId);
        String reason = str(body.reason());
        if (reason.isBlank()) {
            reason = "航班动态调整";
        }

        String msg = "您预订的航班 " + latest.get("flightNo")
            + " 已调整：状态 " + old.get("status") + " -> " + latest.get("status")
            + "，起飞时间 " + old.get("departureTime") + " -> " + latest.get("departureTime")
            + "，到达时间 " + old.get("arrivalTime") + " -> " + latest.get("arrivalTime")
            + "。原因：" + reason;

        List<Map<String, Object>> orders = jdbcTemplate.queryForList(
            "select order_id as orderId, order_no as orderNo, user_id as userId from t_flight_order "
                + "where flight_id=? and order_status in ('PENDING','PAID','COMPLETED','CHECKED_IN')",
            flightId
        );
        for (Map<String, Object> orderRow : orders) {
            Long userId = toLong(orderRow.get("userId"));
            Long orderId = toLong(orderRow.get("orderId"));
            String orderNo = str(orderRow.get("orderNo"));
            if (userId == null || orderId == null) continue;
            String fullMsg = msg + "（订单号：" + orderNo + "）";
            jdbcTemplate.update(
                "insert into t_user_message(user_id, title, content, message_type, related_type, related_id, is_read, create_time) "
                    + "values (?,?,?,?,?,?,0,now())",
                userId, "航班动态通知", fullMsg, "FLIGHT_DYNAMIC", "ORDER", orderId
            );
        }
    }

    /**
     * 管理端删除航班（删）：逻辑删除，将 {@code t_flight.status} 置为 0，不物理删除行。
     *
     * @param flightId 航班 ID
     * @throws BusinessException 当航班不存在或更新行数为 0 时抛出
     */
    @Transactional
    public void deleteFlight(long flightId) {
        int n = jdbcTemplate.update("update t_flight set status=0, update_time=now() where flight_id=?", flightId);
        if (n == 0) {
            throw new BusinessException("航班不存在");
        }
    }

    /**
     * 管理端查询航班座位概览（查）：航班基础信息、总/已售/锁座/可用汇总、按行列生成的座位矩阵（SOLD/HELD/AVAILABLE）及锁座原始行。
     *
     * @param flightId 航班 ID
     * @return Map，键含 {@code flight}、{@code summary}、{@code seats}、{@code seatHolds}
     */
    public Map<String, Object> getFlightSeatOverview(long flightId) {
        Map<String, Object> flight = jdbcTemplate.queryForMap(
            "select f.flight_id as id, f.flight_no as flightNo, f.depart_time as departureTime, f.arrive_time as arrivalTime, "
                + "c1.city_name as departureCity, c2.city_name as arrivalCity, coalesce(f.total_seats,180) as totalSeats, "
                + "coalesce(nullif(trim(f.airline_name), ''), '未命名航司') as airlineName, "
                + "coalesce(f.airline_logo, '') as airlineLogo, "
                + "coalesce(f.flight_duration, '') as flightDuration "
                + "from t_flight f "
                + "join t_city c1 on c1.city_id=f.departure_city_id "
                + "join t_city c2 on c2.city_id=f.arrive_city_id "
                + "where f.flight_id=?",
            flightId
        );

        List<Map<String, Object>> soldRows = jdbcTemplate.queryForList(
            "select distinct c.seat_no as seatNo from t_checkin c join t_flight_order o on o.order_id=c.order_id "
                + "where o.flight_id=? and c.checkin_status in ('CHECKED','CHECKED_IN')",
            flightId
        );
        List<Map<String, Object>> holdRows = jdbcTemplate.queryForList(
            "select seat_no as seatNo from t_seat_hold where flight_id=? and status in ('HELD','CONFIRMED')",
            flightId
        );
        java.util.Set<String> soldSet = new java.util.HashSet<>();
        java.util.Set<String> holdSet = new java.util.HashSet<>();
        for (Map<String, Object> row : soldRows) soldSet.add(String.valueOf(row.get("seatNo")));
        for (Map<String, Object> row : holdRows) holdSet.add(String.valueOf(row.get("seatNo")));

        int totalSeats = ((Number) flight.get("totalSeats")).intValue();
        int rows = Math.max(1, (int) Math.ceil(totalSeats / 6.0));
        String[] cols = {"A", "B", "C", "D", "E", "F"};
        List<Map<String, Object>> seats = new ArrayList<>();
        int count = 0;
        for (int r = 1; r <= rows; r++) {
            for (String c : cols) {
                if (count >= totalSeats) break;
                String seatNo = r + c;
                String status = soldSet.contains(seatNo) ? "SOLD" : (holdSet.contains(seatNo) ? "HELD" : "AVAILABLE");
                Map<String, Object> seat = new HashMap<>();
                seat.put("seatNo", seatNo);
                seat.put("status", status);
                seats.add(seat);
                count++;
            }
        }

        Map<String, Object> summary = new HashMap<>();
        summary.put("totalSeats", totalSeats);
        summary.put("soldSeats", soldSet.size());
        summary.put("heldSeats", holdSet.size());
        summary.put("availableSeats", Math.max(totalSeats - soldSet.size() - holdSet.size(), 0));

        Map<String, Object> result = new HashMap<>();
        result.put("flight", flight);
        result.put("summary", summary);
        result.put("seats", seats);
        result.put("seatHolds", holdRows);
        return result;
    }

    /**
     * 航班起降城市 ID：优先使用管理端传入的 {@code cityId}，否则按城市名精确匹配。
     */
    private long resolveCityId(String cityName, Long cityId) {
        if (cityId != null && cityId > 0) {
            Long cnt = jdbcTemplate.queryForObject("select count(*) from t_city where city_id=?", Long.class, cityId);
            if (cnt != null && cnt > 0) {
                return cityId;
            }
        }
        return cityIdByName(cityName);
    }

    /**
     * 按城市中文名解析 {@code t_city.city_id}，供航班增改时写入起降城市外键。
     *
     * @param cityName 城市名称（精确匹配表内名称）
     * @return 城市主键
     */
    private long cityIdByName(String cityName) {
        requireText(cityName, "城市名称不能为空");
        List<Long> ids = jdbcTemplate.query(
            "select city_id from t_city where city_name = ? limit 1",
            (rs, i) -> rs.getLong(1),
            cityName.trim()
        );
        if (ids.isEmpty()) {
            throw new BusinessException("未找到城市：" + cityName);
        }
        return ids.get(0);
    }

    private long countFlightPaidTicketOrders(long flightId) {
        Long c = jdbcTemplate.queryForObject(
            "select count(*) from t_flight_order where flight_id=? and order_status in ('PAID','COMPLETED','CHECKED_IN')",
            Long.class,
            flightId
        );
        return c == null ? 0L : c;
    }

    private static int clampFlightTotalSeats(Integer raw) {
        if (raw == null) {
            return 180;
        }
        int v = raw;
        if (v < 1) {
            return 1;
        }
        if (v > 500) {
            return 500;
        }
        return v;
    }

    private static String normalizeFlightAirlineName(String raw) {
        String t = str(raw).trim();
        return t.isEmpty() ? "未命名航司" : t;
    }

    private static String trimToNull(String raw) {
        String t = str(raw).trim();
        return t.isEmpty() ? null : t;
    }

    /**
     * 将管理端界面状态枚举转为 {@code t_flight.status} 数值：取消为 0，其余为 1（正常/延误等均视为上架）。
     */
    private static int flightStatusFromUi(String status) {
        if (status != null && "CANCELLED".equalsIgnoreCase(status)) {
            return 0;
        }
        return 1;
    }

    /** 创建/更新航班请求体中的值机策略；非法或空视为 AUTO */
    private static CheckinOverride parseUpsertCheckinOverride(String raw) {
        if (raw == null || raw.isBlank()) {
            return CheckinOverride.AUTO;
        }
        try {
            return CheckinOverride.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return CheckinOverride.AUTO;
        }
    }

    /**
     * 解析并校验票价三列：均非负，且合计大于 0。
     *
     * @return {@code [basePrice, fuelFee, airportFee]}
     */
    private static BigDecimal[] parseFlightFareComponents(FlightUpsertRequest body) {
        BigDecimal base = toDecimal(body.basePrice());
        BigDecimal fuel = toDecimal(body.fuelFee());
        BigDecimal airport = toDecimal(body.airportFee());
        if (base.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("基础票价不能为负数");
        }
        if (fuel.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("燃油附加费不能为负数");
        }
        if (airport.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("机场建设费不能为负数");
        }
        if (base.add(fuel).add(airport).compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("基础票价与附加费之和须大于 0");
        }
        return new BigDecimal[]{base, fuel, airport};
    }

    private static String normalizeAirportJson(String raw) {
        if (raw == null || raw.isBlank()) {
            return "[]";
        }
        String t = raw.trim();
        if (t.startsWith("[")) {
            return t;
        }
        return "[\"" + t.replace("\\", "\\\\").replace("\"", "\\\"") + "\"]";
    }

    private static void requireText(String s, String msg) {
        if (s == null || s.isBlank()) {
            throw new BusinessException(msg);
        }
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private static BigDecimal toDecimal(Object o) {
        if (o == null) {
            return BigDecimal.ZERO;
        }
        if (o instanceof BigDecimal bd) {
            return bd;
        }
        if (o instanceof Number n) {
            return BigDecimal.valueOf(n.doubleValue());
        }
        try {
            return new BigDecimal(String.valueOf(o));
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    private static long parseLong(Object o, String err) {
        if (o == null) {
            throw new BusinessException(err);
        }
        try {
            return Long.parseLong(String.valueOf(o));
        } catch (NumberFormatException e) {
            throw new BusinessException(err);
        }
    }

    private static int parseInt(Object o, int def) {
        if (o == null) {
            return def;
        }
        try {
            return Integer.parseInt(String.valueOf(o));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static Long toLong(Object o) {
        if (o == null) {
            return null;
        }
        try {
            return Long.parseLong(String.valueOf(o).trim());
        } catch (Exception e) {
            return null;
        }
    }
}
