package org.example.admin.masterdata.dto;

import java.math.BigDecimal;

/**
 * 管理端航班新建/更新/动态调整的请求体（与 {@code FlightManage.vue} 表单及动态提交 JSON 对齐）。
 * <p>
 * 起降地：优先使用 {@code departureCityId}/{@code arrivalCityId} 写入外键；为空时回退按城市名精确匹配。
 * 票价拆分为 {@code basePrice} / {@code fuelFee} / {@code airportFee}，与 {@code t_flight} 三列一致；合计须大于 0。
 * {@code reason} 仅动态调整接口使用；普通创建/更新可为空。
 * <p>
 * 座位：仅维护 {@code totalSeats} ↔ {@code t_flight.total_seats}；剩余可售以订单等事实推导（见管理端列表/详情的 {@code availableSeats}）。新建与全量更新均不写 {@code t_flight.available_seats}（由库 DEFAULT 占位，业务勿依赖该列）。
 * 航司：{@code airlineName} 空则落库默认「未命名航司」；{@code airlineLogo}、{@code flightDuration} 可空。
 */
public record FlightUpsertRequest(
    String flightNo,
    String departureCity,
    String arrivalCity,
    Long departureCityId,
    Long arrivalCityId,
    /** 起飞机场（可选）；须属于 {@code departureCityId} 对应城市，且须为 {@code t_airport} 中有效行（外键 fk_flight_departure_airport） */
    Long departureAirportId,
    /** 到达机场（可选）；须属于 {@code arrivalCityId} 对应城市，且须为 {@code t_airport} 中有效行（外键 fk_flight_arrive_airport）；JSON 字段名与列 arrive_airport_id 对应 */
    Long arriveAirportId,
    String departureTime,
    String arrivalTime,
    BigDecimal basePrice,
    BigDecimal fuelFee,
    BigDecimal airportFee,
    /** 总座位数；空或非法时按 180，并限制在 1～500 */
    Integer totalSeats,
    /** 航空公司名称；空则使用库默认「未命名航司」 */
    String airlineName,
    /** 航空公司 Logo URL */
    String airlineLogo,
    /** 飞行时长展示文案，如 {@code 2h30m} */
    String flightDuration,
    String status,
    /** 值机覆盖：AUTO / FORCE_OPEN / FORCE_CLOSED；新建时省略或非法视为 AUTO；全量更新时省略或空串则保持库中原值不变 */
    String checkinOverride,
    String reason
) {
}
