package org.example.admin.commerce.dto;

import java.math.BigDecimal;

/**
 * 管理端创建行李托运申请请求体。
 */
public record BaggageServiceCreateRequest(
    Long orderId,
    Long userId,
    String contactPhone,
    String packageCode,
    BigDecimal baggageWeightKg,
    Boolean oversized,
    String sizeDesc,
    String remark,
    String status
) {
}
