package org.example.admin.masterdata.dto;

import java.math.BigDecimal;

/**
 * 管理端城市新建/更新的请求体（与 {@code POST/PUT /api/admin/cities} JSON 字段对齐）。
 * <p>
 * 作为「主数据域强类型契约」试点，减少 Controller 内对 {@code Map} 的魔法键依赖。
 *
 * @param provinceName 省/自治区/直辖市或国家地区名（与 {@code t_city.province_name} 一致）
 * @param isCapital      是否省会/直辖市
 * @param longitude      经度，可空
 * @param latitude       纬度，可空
 */
public record CityUpsertRequest(
    String cityName,
    String cityCode,
    String airports,
    String provinceName,
    Boolean isCapital,
    BigDecimal longitude,
    BigDecimal latitude
) {
}
