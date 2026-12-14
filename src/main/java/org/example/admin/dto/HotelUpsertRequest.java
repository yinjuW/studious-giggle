package org.example.admin.dto;

import java.math.BigDecimal;

/**
 * 管理端酒店新建/更新请求体（与 {@code HotelManage.vue} 提交字段对齐）。
 * <p>
 * {@code score}：0～9.99，与 {@code t_hotel.score} 一致；{@code commentCount} 非负整数，对应 {@code comment_count}。
 */
public record HotelUpsertRequest(
    String hotelName,
    String cityId,
    String address,
    BigDecimal price,
    Integer starLevel,
    BigDecimal score,
    Integer commentCount
) {
}
