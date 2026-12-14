package org.example.common;

/**
 * 业务规则异常，由 {@link GlobalExceptionHandler} 统一转换为 HTTP 语义下的错误响应。
 */
public class BusinessException extends RuntimeException {
    public BusinessException(String message) {
        super(message);
    }
}

