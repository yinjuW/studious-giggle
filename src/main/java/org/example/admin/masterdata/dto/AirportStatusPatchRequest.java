package org.example.admin.masterdata.dto;

/**
 * {@code PATCH /api/admin/airports/{id}/status} 请求体。
 */
public record AirportStatusPatchRequest(String status) {
}
