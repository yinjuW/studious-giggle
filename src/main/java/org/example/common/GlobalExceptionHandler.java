package org.example.common;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 全局异常处理：业务异常返回 400 语义码，数据库唯一约束与访问异常分别映射，
 * 其余未捕获异常返回通用 500 提示，保证前端拿到统一 {@link R} 结构。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 可预期的业务规则失败（如锁座冲突、状态不允许） */
    @ExceptionHandler(BusinessException.class)
    public R handleBusiness(BusinessException ex) {
        return R.error(400, ex.getMessage());
    }

    /** 缺少必填请求参数（常见于登录未带上 username/password） */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public R handleMissingParam(MissingServletRequestParameterException ex) {
        log.warn("缺少请求参数: {}", ex.getMessage());
        return R.error(400, "请求参数不完整：" + ex.getParameterName());
    }

    /** 查询参数类型不匹配（常见：{@code departureCityId=} 空串无法转为 Long） */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public R handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        String name = ex.getName() != null ? ex.getName() : "参数";
        Object val = ex.getValue();
        log.warn("请求参数类型错误: {} = {} ({})", name, val, ex.getMessage());
        return R.error(400, "参数格式不正确：" + name + "（请去掉空值或填写有效数字）");
    }

    /** 请求体 JSON 解析失败等 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public R handleNotReadable(HttpMessageNotReadableException ex) {
        log.warn("请求体无法解析: {}", ex.getMessage());
        return R.error(400, "请求体格式不正确");
    }

    /** {@code @Valid} 请求体字段校验失败（如 flightId 为空、seatNos 为空列表） */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public R handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        FieldError fe = ex.getBindingResult().getFieldError();
        String detail = fe != null ? fe.getField() + " " + fe.getDefaultMessage() : ex.getMessage();
        log.warn("请求体验证失败: {}", detail);
        return R.error(400, "参数校验失败：" + detail);
    }

    /**
     * 部分场景下（如 {@code @RequestBody} 绑定为 Java record）校验失败会以约束违例形式抛出，
     * 若不单独处理会落入通用 {@link #handleAny(Exception)} 并误报为「服务异常」。
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public R handleConstraintViolation(ConstraintViolationException ex) {
        String detail = ex.getConstraintViolations().stream()
            .map(ConstraintViolation::getMessage)
            .findFirst()
            .orElse(ex.getMessage());
        log.warn("约束校验失败: {}", detail);
        return R.error(400, "参数校验失败：" + detail);
    }

    /** Spring Framework 6.1+ 控制器方法校验（含部分 {@code @RequestBody} 场景） */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public R handleHandlerMethodValidation(HandlerMethodValidationException ex) {
        log.warn("请求方法校验失败: {}", ex.getMessage());
        return R.error(400, "参数校验失败：" + ex.getMessage());
    }

    /** 数据库唯一索引冲突（如重复候补、重复支付单号等） */
    @ExceptionHandler(DuplicateKeyException.class)
    public R handleDuplicate(DuplicateKeyException ex) {
        return R.error(400, "重复提交或数据已存在");
    }

    /** JDBC/SQL 执行失败 */
    @ExceptionHandler(DataAccessException.class)
    public R handleDataAccess(DataAccessException ex) {
        return R.error(500, "数据库操作失败，请检查表结构与字段");
    }

    /** 兜底：避免堆栈信息直接暴露给客户端 */
    @ExceptionHandler(Exception.class)
    public R handleAny(Exception ex) {
        log.error("未分类异常（请根据下方栈信息排查）: {} - {}", ex.getClass().getName(), ex.getMessage(), ex);
        return R.error(500, "服务异常，请稍后重试");
    }
}

