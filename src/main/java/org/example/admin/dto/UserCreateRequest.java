package org.example.admin.dto;

/**
 * 管理端创建用户请求体（与 {@code UserManage.vue} / {@code AdminAccountManage.vue} 提交字段对齐）。
 */
public record UserCreateRequest(
    String username,
    String phone,
    String password,
    String realName,
    String email,
    String idCard,
    Object gender,
    String role,
    /** 写入 {@code t_admin_user.role_code}，仅允许 {@code OPERATOR}/{@code VIEWER}；缺省为 {@code OPERATOR}。 */
    String adminRole,
    Boolean enabled
) {
}
