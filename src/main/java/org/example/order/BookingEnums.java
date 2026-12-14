package org.example.order;

/**
 * 预订域枚举常量，统一管理业务状态，避免在业务代码中散落硬编码字符串。
 */
public final class BookingEnums {
    private BookingEnums() {
    }

    /**
     * 机票订单状态，与表 {@code t_flight_order.order_status} 一致；管理端「订单列表 / 详情」里的「状态」列即读此字段。
     * <p>
     * 与值机的关系：网上值机写入 {@code t_checkin}；订单进入 {@link #CHECKED_IN} 在 {@code InMemoryBookingService#startCheckin} 中完成。
     * 取消值机时若本订单下已无任何「有效值机」记录，应把订单状态从 {@link #CHECKED_IN} 恢复为 {@link #PAID}，否则后台列表会一直显示已值机。
     */
    public static final class OrderStatus {
        /** 已占座生成订单，尚未支付（可能关联锁座过期自动取消）。 */
        public static final String CREATED = "CREATED";
        /** 已支付出票，可办理值机、退票（业务规则见服务层）。 */
        public static final String PAID = "PAID";
        /**
         * 已办理网上值机：至少一名乘客在 {@code t_checkin} 中为有效值机态（{@code checkin_status = CHECKED}）。
         * 首次从 {@link #PAID} 进入本状态；多乘客时第二名乘客值机不再改订单状态（已是本状态）。
         */
        public static final String CHECKED_IN = "CHECKED_IN";
        /**
         * 行程已结束：仅允许从 {@link #PAID} 或 {@link #CHECKED_IN} 进入；由定时任务在关联航班
         * {@code t_flight.arrive_time} 已过且航班有效时批量写入（见 {@code InMemoryBookingService#completeOrdersAfterFlightArrival}）。
         */
        public static final String COMPLETED = "COMPLETED";
        /** 未支付超时或用户取消等。 */
        public static final String CANCELLED = "CANCELLED";
        /** 已退票。 */
        public static final String REFUNDED = "REFUNDED";

        private OrderStatus() {
        }
    }

    public static final class SeatHoldStatus {
        public static final String HELD = "HELD";
        public static final String CONFIRMED = "CONFIRMED";
        public static final String RELEASED = "RELEASED";
        public static final String EXPIRED = "EXPIRED";

        private SeatHoldStatus() {
        }
    }

    public static final class CheckinStatus {
        public static final String CHECKED = "CHECKED";
        public static final String CANCELLED = "CANCELLED";

        private CheckinStatus() {
        }
    }

    public static final class PayStatus {
        public static final String SUCCESS = "SUCCESS";
        public static final String FAIL = "FAIL";
        public static final String PENDING = "PENDING";

        private PayStatus() {
        }
    }

    public static final class PayType {
        public static final String WECHAT = "WECHAT";
        public static final String ALIPAY = "ALIPAY";
        public static final String BANK_CARD = "BANK_CARD";

        private PayType() {
        }
    }
}
