package org.example.admin.dto;

/**
 * {@code PATCH /api/admin/hotels/{id}/status} 请求体。
 */
public record HotelStatusPatchRequest(String status) {
}
