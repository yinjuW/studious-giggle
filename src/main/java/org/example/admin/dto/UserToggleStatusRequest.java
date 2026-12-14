package org.example.admin.dto;

/**
 * 管理端切换用户启用状态（{@code POST .../toggle-status}）请求体；{@code enabled} 可省略，缺省为 {@code true}。
 */
public record UserToggleStatusRequest(Boolean enabled) {
}
