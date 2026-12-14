package org.example.admin.commerce.dto;

/**
 * 管理端创建特殊旅客服务申请请求体。
 */
public record SpecialPassengerServiceCreateRequest(
    Long orderId,
    Long userId,
    String serviceType,
    String passengerInfo,
    String serviceRequirement,
    String materialUrls
) {
}
