package org.example.admin.dto;

/**
 * 管理端攻略新建/更新请求体（与 {@code StrategyManage.vue} 的 {@code payload} 对齐）。
 * <p>
 * {@code cityId} 与前端一致可为数字字符串，由服务层解析为 long。
 * <p>
 * {@code cityHotelIds}：可选，JSON 数组字符串（如 {@code [1,2,3]}），写入 {@code t_strategy.city_hotel_ids}；空串视为清空。
 */
public record StrategyUpsertRequest(
    String cityId,
    String title,
    String content,
    String type,
    String coverImageUrl,
    /** JSON 数组，酒店主键 ID 列表；可空 */
    String cityHotelIds
) {
}
