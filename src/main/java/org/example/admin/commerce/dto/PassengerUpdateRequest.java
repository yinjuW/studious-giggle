package org.example.admin.commerce.dto;

/**
 * 管理端更新乘客请求体（与前端乘客字段对齐；{@code gender} 可为数字或字符串，交由 {@link org.example.util.GenderUtil} 解析）。
 */
public record PassengerUpdateRequest(
    String passengerName,
    String idType,
    String idNo,
    String phone,
    Object gender
) {
}
