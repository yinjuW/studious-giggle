package org.example.admin.commerce.dto;

/**
 * 管理端审核特殊旅客服务请求体。
 */
public record SpecialPassengerAuditRequest(String status, String auditOpinion) {
}
