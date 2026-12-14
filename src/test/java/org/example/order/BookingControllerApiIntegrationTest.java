package org.example.order;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.support.AbstractBookingMySqlIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 预订 HTTP API 集成测试：经 {@link org.springframework.test.web.servlet.MockMvc} 走拦截器、参数绑定与全局异常，
 * 覆盖鉴权失败与「登录 → 锁座 → 下单 → 支付」主链路。
 */
class BookingControllerApiIntegrationTest extends AbstractBookingMySqlIntegrationTest {

    private static final long FLIGHT_IT = 920001L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("未携带 Token 调用锁座接口：HTTP 200 且业务码 401（与前端约定一致）")
    void seatHoldWithoutTokenReturns401Code() throws Exception {
        mockMvc.perform(
                post("/api/seat-holds")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"flightId\":" + FLIGHT_IT + ",\"seatNo\":\"41C\"}")
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(401))
            .andExpect(jsonPath("$.msg").value("请先登录"));
    }

    @Test
    @DisplayName("登录后完整走通：锁座 → 下单 → 模拟支付成功")
    void loginHoldOrderPayEndToEnd() throws Exception {
        MvcResult login = mockMvc.perform(
                post("/api/auth/login")
                    .param("username", "it_booker")
                    .param("password", "it_Passw0rd!")
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(0))
            .andReturn();

        JsonNode root = objectMapper.readTree(login.getResponse().getContentAsString());
        String token = root.path("token").asText();
        assertThat(token).isNotBlank();

        MvcResult holdRes = mockMvc.perform(
                post("/api/seat-holds")
                    .header("Token", token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"flightId\":" + FLIGHT_IT + ",\"seatNo\":\"42D\"}")
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(0))
            .andReturn();

        JsonNode holdData = objectMapper.readTree(holdRes.getResponse().getContentAsString()).path("data");
        String holdId = holdData.path("holdId").asText();
        assertThat(holdId).isNotBlank();

        MvcResult orderRes = mockMvc.perform(
                post("/api/orders")
                    .header("Token", token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"holdId\":\"" + holdId + "\",\"passengerIds\":[910001],\"cabinType\":\"ECONOMY\"}")
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(0))
            .andReturn();

        long orderId = objectMapper.readTree(orderRes.getResponse().getContentAsString())
            .path("data").path("orderId").asLong();
        assertThat(orderId).isPositive();

        String payNo = "PAY_MVC_" + System.nanoTime();
        mockMvc.perform(
                post("/api/payments/simulate")
                    .header("Token", token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"orderId\":" + orderId + ",\"paymentNo\":\"" + payNo
                        + "\",\"payType\":\"ALIPAY\",\"success\":true}")
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(0))
            .andExpect(jsonPath("$.msg").value("支付成功"));

        String orderStatus = jdbcTemplate.queryForObject(
            "select order_status from t_flight_order where order_id = ?",
            String.class,
            orderId
        );
        assertThat(orderStatus).isEqualTo("PAID");
    }
}
