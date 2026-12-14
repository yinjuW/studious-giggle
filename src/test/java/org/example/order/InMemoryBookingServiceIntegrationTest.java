package org.example.order;

import org.example.common.BusinessException;
import org.example.support.AbstractBookingMySqlIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 预订核心业务服务层集成测试：直接调用 {@link InMemoryBookingService}，断言数据库最终状态，
 * 覆盖锁座、下单、支付、幂等与跨用户隔离等规则。
 */
class InMemoryBookingServiceIntegrationTest extends AbstractBookingMySqlIntegrationTest {

    private static final long FLIGHT_IT = 920001L;
    private static final long USER_A = 900001L;
    private static final long USER_B = 900002L;
    private static final long PASS_A = 910001L;
    private static final long PASS_B = 910002L;
    private static final long PASS_A2 = 910003L;

    @Autowired
    private InMemoryBookingService bookingService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("锁座：合法用户锁指定座位后 t_seat_hold 为 HELD")
    void holdPersistsHeldRow() {
        var hold = bookingService.holdSeat(USER_A, FLIGHT_IT, "33A", "SELF_ORDER");

        assertThat(hold.holdId).isNotBlank();
        assertThat(hold.seatNo).isEqualTo("33A");
        assertThat(hold.status).isEqualTo(BookingEnums.SeatHoldStatus.HELD);

        String status = jdbcTemplate.queryForObject(
            "select status from t_seat_hold where hold_id = ?",
            String.class,
            hold.holdId
        );
        assertThat(status).isEqualTo("HELD");
    }

    @Test
    @DisplayName("锁座：同一航班同一座位已被他人 HELD 时再次锁座被拒绝")
    void duplicateSeatRejected() {
        bookingService.holdSeat(USER_A, FLIGHT_IT, "34B", "SELF_ORDER");

        assertThatThrownBy(() -> bookingService.holdSeat(USER_B, FLIGHT_IT, "34B", "SELF_ORDER"))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("已被占用");
    }

    @Test
    @DisplayName("下单：锁座持有人生成 CREATED 订单，金额按航班票价，seat_hold 绑定 order_id")
    void createOrderHappyPathAmountAndBinding() {
        var hold = bookingService.holdSeat(USER_A, FLIGHT_IT, "35C", "SELF_ORDER");

        var order = bookingService.createOrderFromHold(
            USER_A, hold.holdId, List.of(PASS_A), "ECONOMY", new BigDecimal("1.00")
        );

        assertThat(order.totalAmount).isEqualByComparingTo("500.00");
        assertThat(order.status).isEqualTo(BookingEnums.OrderStatus.CREATED);

        Long orderId = jdbcTemplate.queryForObject(
            "select order_id from t_flight_order where order_id = ? and order_status = 'CREATED'",
            Long.class,
            order.orderId
        );
        assertThat(orderId).isEqualTo(order.orderId);

        Long bound = jdbcTemplate.queryForObject(
            "select order_id from t_seat_hold where hold_id = ?",
            Long.class,
            hold.holdId
        );
        assertThat(bound).isEqualTo(order.orderId);
    }

    @Test
    @DisplayName("下单：非锁座持有人无法基于他人 holdId 下单")
    void wrongUserCannotConsumeOthersHold() {
        var hold = bookingService.holdSeat(USER_A, FLIGHT_IT, "36D", "SELF_ORDER");

        assertThatThrownBy(() -> bookingService.createOrderFromHold(
            USER_B, hold.holdId, List.of(PASS_B), "ECONOMY", new BigDecimal("599.00")
        ))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("锁座不存在或不可用");
    }

    @Test
    @DisplayName("下单：乘客必须属于当前用户")
    void passengerMustBelongToUser() {
        var hold = bookingService.holdSeat(USER_A, FLIGHT_IT, "37E", "SELF_ORDER");

        assertThatThrownBy(() -> bookingService.createOrderFromHold(
            USER_A, hold.holdId, List.of(PASS_B), "ECONOMY", new BigDecimal("599.00")
        ))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("无效乘客");
    }

    @Test
    @DisplayName("支付成功：订单 PAID、锁座 CONFIRMED、支付流水 SUCCESS")
    void paySuccessUpdatesOrderHoldAndPayment() {
        var hold = bookingService.holdSeat(USER_A, FLIGHT_IT, "38F", "SELF_ORDER");
        var order = bookingService.createOrderFromHold(
            USER_A, hold.holdId, List.of(PASS_A), "ECONOMY", new BigDecimal("599.00")
        );

        var paid = bookingService.pay(USER_A, order.orderId, "PAY_IT_" + System.nanoTime(), "ALIPAY", true);

        assertThat(paid.status).isEqualTo(BookingEnums.OrderStatus.PAID);

        String orderStatus = jdbcTemplate.queryForObject(
            "select order_status from t_flight_order where order_id = ?",
            String.class,
            order.orderId
        );
        assertThat(orderStatus).isEqualTo("PAID");

        String holdStatus = jdbcTemplate.queryForObject(
            "select status from t_seat_hold where hold_id = ?",
            String.class,
            hold.holdId
        );
        assertThat(holdStatus).isEqualTo("CONFIRMED");

        String payStatus = jdbcTemplate.queryForObject(
            "select pay_status from t_payment where order_id = ? order by pay_id desc limit 1",
            String.class,
            order.orderId
        );
        assertThat(payStatus).isEqualTo("SUCCESS");
    }

    @Test
    @DisplayName("支付失败：订单仍为 CREATED，写入 FAIL 支付流水")
    void payFailKeepsCreatedAndLogsFailPayment() {
        var hold = bookingService.holdSeat(USER_A, FLIGHT_IT, "39A", "SELF_ORDER");
        var order = bookingService.createOrderFromHold(
            USER_A, hold.holdId, List.of(PASS_A), "ECONOMY", new BigDecimal("599.00")
        );
        String payNo = "PAY_FAIL_" + System.nanoTime();

        var after = bookingService.pay(USER_A, order.orderId, payNo, "WECHAT", false);

        assertThat(after.status).isEqualTo(BookingEnums.OrderStatus.CREATED);
        String payStatus = jdbcTemplate.queryForObject(
            "select pay_status from t_payment where pay_no = ?",
            String.class,
            payNo
        );
        assertThat(payStatus).isEqualTo("FAIL");
    }

    @Test
    @DisplayName("多乘客：批量锁座 + holdIds 下单，总价为单人票价×人数，支付后两条锁座均 CONFIRMED")
    void multiPassengerTwoHoldsOrderAndPay() {
        var holds = bookingService.holdSeats(USER_A, FLIGHT_IT, List.of("41A", "41B"), "SELF_ORDER");
        assertThat(holds).hasSize(2);

        var order = bookingService.createOrderFromHolds(
            USER_A,
            List.of(holds.get(0).holdId, holds.get(1).holdId),
            List.of(PASS_A, PASS_A2),
            "ECONOMY",
            new BigDecimal("1.00")
        );

        assertThat(order.totalAmount).isEqualByComparingTo("1000.00");

        var paid = bookingService.pay(USER_A, order.orderId, "PAY_MULTI_" + System.nanoTime(), "ALIPAY", true);
        assertThat(paid.status).isEqualTo(BookingEnums.OrderStatus.PAID);

        Integer confirmed = jdbcTemplate.queryForObject(
            "select count(*) from t_seat_hold where order_id = ? and status = 'CONFIRMED'",
            Integer.class,
            order.orderId
        );
        assertThat(confirmed).isEqualTo(2);
    }

    @Test
    @DisplayName("支付幂等：同一 paymentNo 重复调用不产生第二条支付记录")
    void idempotentByPaymentNo() {
        var hold = bookingService.holdSeat(USER_A, FLIGHT_IT, "40B", "SELF_ORDER");
        var order = bookingService.createOrderFromHold(
            USER_A, hold.holdId, List.of(PASS_A), "ECONOMY", new BigDecimal("599.00")
        );
        String payNo = "PAY_IDEM_" + System.nanoTime();

        bookingService.pay(USER_A, order.orderId, payNo, "ALIPAY", true);
        bookingService.pay(USER_A, order.orderId, payNo, "ALIPAY", true);

        Integer cnt = jdbcTemplate.queryForObject(
            "select count(*) from t_payment where pay_no = ?",
            Integer.class,
            payNo
        );
        assertThat(cnt).isEqualTo(1);
    }
}
