package org.example.order;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * 预订相关请求体（Java record + Bean Validation），供 {@link org.example.order.BookingController} 入参校验使用。
 */
public class OrderModels {
    public record SeatHoldRequest(@NotNull Long flightId, String seatNo) {
    }

    /** 一次锁定多座（同一航班），事务内执行；用于多乘客各一座。 */
    public record SeatHoldBatchRequest(@NotNull Long flightId, @NotEmpty List<String> seatNos) {
    }

    /**
     * 创建订单：二选一
     * <ul>
     *   <li>{@code holdId}：单个锁座，{@code passengerIds} 必须恰好 1 人；</li>
     *   <li>{@code holdIds}：与 {@code passengerIds} 数量相同，按序一一对应多座。</li>
     * </ul>
     */
    public record CreateOrderRequest(String holdId, java.util.List<String> holdIds, java.util.List<Long> passengerIds, String cabinType) {
    }

    public record SimulatePayRequest(@NotNull Long orderId, @NotNull String paymentNo, @NotNull String payType, @NotNull Boolean success) {
    }

    public record WaitlistRequest(@NotNull Long flightId, Integer priority) {
    }

    public record CheckinStartRequest(@NotNull Long orderId, @NotNull Long passengerId, String seatNo) {
    }

    public record CheckinCancelRequest(@NotNull Long orderId, @NotNull Long passengerId) {
    }

    public record ChangeSeatRequest(@NotNull Long orderId, @NotNull Long passengerId, @NotNull String newSeatNo) {
    }

    public record PreSeatRequest(@NotNull Long orderId, @NotNull String seatNo) {
    }

    public record CancelOrderRequest(String cancelReason) {
    }

    public record RefundOrderRequest(String refundReason) {
    }
}

