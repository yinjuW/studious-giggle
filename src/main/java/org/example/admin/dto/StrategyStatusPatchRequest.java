package org.example.admin.dto;

/**
 * {@code PATCH /api/admin/strategies/{id}/status} 请求体。
 */
public record StrategyStatusPatchRequest(String status) {
}
