package org.example.baggage;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 额外行李服务支付请求（与机票 {@code /api/payments/simulate} 类似：幂等 pay_no、成功写 {@code t_payment} 并更新服务状态）。
 */
public record BaggageSimulatePayRequest(
    @NotNull Long baggageId,
    @NotBlank String paymentNo,
    @NotBlank String payType,
    @NotNull Boolean success
) {}
