package org.example.admin.dto;

import com.fasterxml.jackson.annotation.JsonSetter;

/**
 * 管理端更新前台用户请求体。
 * <p>
 * 是否出现 {@code gender} 键会影响是否沿用库中已有性别（与原先 Map 的 {@code containsKey("gender")} 一致），故通过 {@link #setGender(Object)} 单独反序列化。
 */
public final class UserUpdateRequest {
    private String phone;
    private String realName;
    private String email;
    private String idCard;
    private Object gender;
    private boolean genderKeyPresent;
    private String role;
    /** 非空时更新 {@code t_admin_user.role_code}（仅 {@code OPERATOR}/{@code VIEWER}）。 */
    private String adminRole;
    private Boolean enabled;

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getRealName() {
        return realName;
    }

    public void setRealName(String realName) {
        this.realName = realName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getIdCard() {
        return idCard;
    }

    public void setIdCard(String idCard) {
        this.idCard = idCard;
    }

    @JsonSetter("gender")
    public void setGender(Object gender) {
        this.gender = gender;
        this.genderKeyPresent = true;
    }

    public Object getGender() {
        return gender;
    }

    public boolean isGenderKeyPresent() {
        return genderKeyPresent;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getAdminRole() {
        return adminRole;
    }

    public void setAdminRole(String adminRole) {
        this.adminRole = adminRole;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }
}
