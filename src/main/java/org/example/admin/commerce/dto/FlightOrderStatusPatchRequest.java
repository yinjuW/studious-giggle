package org.example.admin.commerce.dto;

/**
 * 管理端机票订单状态变更（{@code PUT .../orders/{id}/status}）请求体。
 */
public record FlightOrderStatusPatchRequest(String status) {
}
