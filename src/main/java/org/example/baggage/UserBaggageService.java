package org.example.baggage;

import jakarta.servlet.http.HttpServletRequest;
import org.example.common.BusinessException;
import org.example.common.R;
import org.example.common.SessionUserIds;
import org.example.order.BookingEnums;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 用户端额外行李托运：套餐列表、我的申请、基于已支付订单提交申请。
 * <p>
 * {@link BaggageServiceController} 仅负责 HTTP 映射。
 */
@Service
public class UserBaggageService {
    private final JdbcTemplate jdbcTemplate;
    private static final DateTimeFormatter APPLY_NO_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    public UserBaggageService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public R listPackages() {
        return R.ok(buildPackages());
    }

    public R listMyApplications(HttpServletRequest request) {
        Long userId = currentUserId(request);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select "
                + "b.baggage_id as id, "
                + "b.apply_no as applyNo, "
                + "b.order_id as orderId, "
                + "b.flight_id as flightId, "
                + "f.flight_no as flightNo, "
                + "f.depart_time as departTime, "
                + "b.package_code as packageCode, "
                + "b.package_name as packageName, "
                + "b.baggage_weight as baggageWeight, "
                + "b.package_price as packagePrice, "
                + "b.total_amount as totalAmount, "
                + "b.service_status as status, "
                + "b.contact_phone as contactPhone, "
                + "b.remark as remark, "
                + "b.create_time as createTime "
                + "from t_baggage_service b "
                + "left join t_flight f on f.flight_id = b.flight_id "
                + "where b.user_id = ? "
                + "order by b.baggage_id desc",
            userId
        );
        return R.ok(rows);
    }

    public R apply(Map<String, Object> body, HttpServletRequest request) {
        Long userId = currentUserId(request);
        Long orderId = asLong(body.get("orderId"), "订单ID不能为空");
        String packageCode = required(body.get("packageCode"), "请选择行李套餐");
        String contactPhone = required(body.get("contactPhone"), "请填写联系电话");
        String remark = nullableTrim(body.get("remark"));
        if (contactPhone.length() > 20) {
            throw new BusinessException("联系电话格式不正确");
        }

        List<Map<String, Object>> orderRows = jdbcTemplate.queryForList(
            "select order_id, order_no, flight_id, order_status from t_flight_order where order_id = ? and user_id = ?",
            orderId,
            userId
        );
        if (orderRows.isEmpty()) {
            throw new BusinessException("订单不存在或无权限申请行李服务");
        }
        Map<String, Object> order = orderRows.get(0);
        String orderStatus = String.valueOf(order.get("order_status"));
        if (!"PAID".equals(orderStatus) && !"CHECKED_IN".equals(orderStatus) && !"COMPLETED".equals(orderStatus)) {
            throw new BusinessException("仅已支付订单可办理额外行李托运");
        }

        Integer exists = jdbcTemplate.queryForObject(
            "select count(1) from t_baggage_service where user_id = ? and order_id = ? and service_status in ('APPLIED','PAID')",
            Integer.class,
            userId,
            orderId
        );
        if (exists != null && exists > 0) {
            throw new BusinessException("该订单已存在有效的额外行李申请");
        }

        Map<String, Object> pkg = findPackage(packageCode);
        String applyNo = "BG" + LocalDateTime.now().format(APPLY_NO_TIME) + ThreadLocalRandom.current().nextInt(100, 999);
        Long flightId = ((Number) order.get("flight_id")).longValue();
        BigDecimal amount = (BigDecimal) pkg.get("price");
        jdbcTemplate.update(
            "insert into t_baggage_service("
                + "apply_no, order_id, user_id, flight_id, package_code, package_name, baggage_weight, package_price, total_amount, service_status, contact_phone, remark, create_time, update_time"
                + ") values(?,?,?,?,?,?,?,?,?,?,?,?,now(),now())",
            applyNo,
            orderId,
            userId,
            flightId,
            pkg.get("code"),
            pkg.get("name"),
            pkg.get("weight"),
            amount,
            amount,
            "APPLIED",
            contactPhone,
            remark
        );
        Long newBaggageId = jdbcTemplate.queryForObject(
            "select baggage_id from t_baggage_service where apply_no = ? limit 1",
            Long.class,
            applyNo
        );

        return R.ok()
            .put("applyNo", applyNo)
            .put("orderId", orderId)
            .put("baggageId", newBaggageId)
            .put("status", "APPLIED")
            .put("amount", amount)
            .put("msg", "额外行李托运申请已提交");
    }

    /**
     * 行李附加服务支付：幂等键为 {@code paymentNo}；成功时写 {@code t_payment}（{@code order_type=BAGGAGE}，{@code order_id=baggage_id}）并置 {@code PAID}。
     */
    @Transactional(rollbackFor = Exception.class)
    public R simulatePay(BaggageSimulatePayRequest req, HttpServletRequest request) {
        Long userId = currentUserId(request);
        Long baggageId = req.baggageId();
        String paymentNo = required(req.paymentNo(), "支付编号不能为空").trim();
        String payType = required(req.payType(), "支付方式不能为空").trim();
        boolean wantSuccess = Boolean.TRUE.equals(req.success());
        validatePayType(payType);
        if (paymentNo.length() > 40) {
            throw new BusinessException("支付单号过长");
        }

        String existingPay = findPayStatus(paymentNo);
        if (BookingEnums.PayStatus.SUCCESS.equals(existingPay)) {
            return R.ok().put("msg", "该支付单已处理成功").put("status", "PAID");
        }

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select baggage_id, user_id, total_amount, service_status from t_baggage_service where baggage_id = ? and user_id = ?",
            baggageId,
            userId
        );
        if (rows.isEmpty()) {
            throw new BusinessException("记录不存在或无权限");
        }
        Map<String, Object> row = rows.get(0);
        String st = String.valueOf(row.get("service_status"));
        if (!"APPLIED".equalsIgnoreCase(st)) {
            throw new BusinessException("仅「已申请」状态的行李服务可支付，当前状态：" + st);
        }
        BigDecimal amount = toBigDecimal(row.get("total_amount"));
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("应付金额无效");
        }

        if (!wantSuccess) {
            jdbcTemplate.update(
                "insert into t_payment(pay_no,order_type,order_id,pay_amount,pay_type,pay_status,pay_time,create_time,update_time) "
                    + "values(?,?,?,?,?,?,now(),now(),now())",
                paymentNo,
                "BAGGAGE",
                baggageId,
                amount,
                payType,
                BookingEnums.PayStatus.FAIL
            );
            return R.error(1, "支付失败").put("paymentNo", paymentNo);
        }

        jdbcTemplate.update(
            "insert into t_payment(pay_no,order_type,order_id,pay_amount,pay_type,pay_status,pay_time,create_time,update_time) "
                + "values(?,?,?,?,?,?,now(),now(),now())",
            paymentNo,
            "BAGGAGE",
            baggageId,
            amount,
            payType,
            BookingEnums.PayStatus.SUCCESS
        );
        int updated = jdbcTemplate.update(
            "update t_baggage_service set service_status = 'PAID', update_time = now() "
                + "where baggage_id = ? and user_id = ? and upper(trim(service_status)) = 'APPLIED'",
            baggageId,
            userId
        );
        if (updated == 0) {
            throw new BusinessException("更新行李服务状态失败，请刷新后重试");
        }
        return R.ok()
            .put("msg", "支付成功")
            .put("status", "PAID")
            .put("paymentNo", paymentNo)
            .put("baggageId", baggageId);
    }

    private String findPayStatus(String payNo) {
        try {
            return jdbcTemplate.queryForObject(
                "select pay_status from t_payment where pay_no = ? limit 1",
                String.class,
                payNo
            );
        } catch (Exception ex) {
            return null;
        }
    }

    private void validatePayType(String payType) {
        if (!BookingEnums.PayType.WECHAT.equals(payType)
            && !BookingEnums.PayType.ALIPAY.equals(payType)
            && !BookingEnums.PayType.BANK_CARD.equals(payType)) {
            throw new BusinessException("支付方式无效");
        }
    }

    private BigDecimal toBigDecimal(Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof BigDecimal bd) {
            return bd;
        }
        if (raw instanceof Number n) {
            return BigDecimal.valueOf(n.doubleValue());
        }
        try {
            return new BigDecimal(String.valueOf(raw).trim());
        } catch (Exception ex) {
            return null;
        }
    }

    private List<Map<String, Object>> buildPackages() {
        List<Map<String, Object>> packages = new ArrayList<>();
        packages.add(pkg("BAG_5KG", "5kg 额外行李", 5, "适合短途出行或轻装补差", new BigDecimal("120.00")));
        packages.add(pkg("BAG_10KG", "10kg 额外行李", 10, "适合返程伴手礼或中短期出行", new BigDecimal("210.00")));
        packages.add(pkg("BAG_15KG", "15kg 额外行李", 15, "适合家庭出行或多件托运", new BigDecimal("300.00")));
        packages.add(pkg("BAG_20KG", "20kg 额外行李", 20, "适合长途/留学/差旅大件行李", new BigDecimal("380.00")));
        return packages;
    }

    private Map<String, Object> findPackage(String packageCode) {
        return buildPackages().stream()
            .filter(item -> String.valueOf(item.get("code")).equalsIgnoreCase(packageCode))
            .findFirst()
            .orElseThrow(() -> new BusinessException("无效的行李套餐"));
    }

    private Map<String, Object> pkg(String code, String name, int weight, String desc, BigDecimal price) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("code", code);
        item.put("name", name);
        item.put("weight", weight);
        item.put("description", desc);
        item.put("price", price);
        return item;
    }

    private Long currentUserId(HttpServletRequest request) {
        return SessionUserIds.requireUserId(request);
    }

    private String nullableTrim(Object raw) {
        if (raw == null) {
            return null;
        }
        String value = String.valueOf(raw).trim();
        return value.isEmpty() ? null : value;
    }

    private String required(Object raw, String message) {
        String value = nullableTrim(raw);
        if (value == null) {
            throw new BusinessException(message);
        }
        return value;
    }

    private Long asLong(Object raw, String message) {
        String value = required(raw, message);
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException ex) {
            throw new BusinessException(message);
        }
    }
}
