package org.example.admin.masterdata.dto;

/**
 * 管理端机场新建/更新的请求体（与 {@code POST /api/admin/airports}、{@code PUT .../airports/{id}} JSON 对齐）。
 * <p>
 * 创建时 {@code status} 可为空（服务端默认启用）；更新时用于与前端「启用/停用」表单一致。
 * <p>
 * 当库表含 {@code province_name}/{@code city_name} 时：{@code provinceName}、{@code airportCityName} 可选手填；
 * 留空则由 {@code t_city} 对应城市记录补全（与「有列」分支写入逻辑一致）。
 */
public record AirportUpsertRequest(
    String airportName,
    String iataCode,
    Long cityId,
    String airportType,
    String status,
    String remark,
    /** 省份/自治区/直辖市；可空，由城市主数据推导 */
    String provinceName,
    /** 写入 {@code t_airport.city_name} 的展示用城市名；可空，默认取 {@code t_city.city_name} */
    String airportCityName
) {
}
