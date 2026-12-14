package org.example.admin.commerce.dto;

/**
 * 管理端更新特殊旅客服务申请请求体。
 */
public record SpecialPassengerServiceUpdateRequest(
    String serviceType,
    String passengerInfo,
    String serviceRequirement,
    String materialUrls
) {
}
