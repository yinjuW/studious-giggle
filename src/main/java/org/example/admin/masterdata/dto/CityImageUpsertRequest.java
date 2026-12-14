package org.example.admin.masterdata.dto;

/**
 * 管理端城市风景图新建/更新的请求体（与 {@code CityImageManage.vue} 提交 JSON 对齐）。
 */
public record CityImageUpsertRequest(
    Long cityId,
    String title,
    String imageUrl,
    String sourceType,
    Integer sort,
    Boolean isMain,
    Boolean status
) {
}
