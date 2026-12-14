package org.example.admin.commerce.dto;

import java.math.BigDecimal;

/**
 * 管理端更新行李托运记录请求体。
 */
public record BaggageServiceUpdateRequest(
    BigDecimal baggageWeightKg,
    Boolean oversized,
    String sizeDesc,
    String contactPhone,
    String remark,
    String status
) {
}
