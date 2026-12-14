package org.example.common;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 从 {@link jakarta.servlet.http.HttpSession} 读取当前登录用户 ID。
 * 兼容 {@link Long} 与 JDBC/反序列化常见的 {@link Number} 子类型，避免仅接受 {@code Long} 时误判为未登录。
 */
public final class SessionUserIds {

    private SessionUserIds() {
    }

    public static Long requireUserId(HttpServletRequest request) {
        Object raw = request.getSession().getAttribute("userId");
        if (raw == null) {
            throw new BusinessException("请先登录");
        }
        if (raw instanceof Long l) {
            return l;
        }
        if (raw instanceof Number n) {
            return n.longValue();
        }
        throw new BusinessException("登录状态异常，请重新登录");
    }
}
