package org.example.common;

import java.util.HashMap;

/**
 * 统一 JSON 响应体：{@code code}、{@code msg}，成功时可选 {@code data}，错误时可用 {@link #put} 附加字段。
 */
public class R extends HashMap<String, Object> {
    public static final int SUCCESS = 0;

    public R() {
        put("code", SUCCESS);
        put("msg", "success");
    }

    public static R ok() {
        return new R();
    }

    public static R ok(Object data) {
        return ok().putData(data);
    }

    public static R error(int code, String msg) {
        R r = new R();
        r.put("code", code);
        r.put("msg", msg);
        return r;
    }

    public static R error(String msg) {
        return error(1, msg);
    }

    public R putData(Object data) {
        put("data", data);
        return this;
    }

    @Override
    public R put(String key, Object value) {
        super.put(key, value);
        return this;
    }
}

