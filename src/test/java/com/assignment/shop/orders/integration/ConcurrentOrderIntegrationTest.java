package com.assignment.shop.orders.integration;

import com.assignment.shop.orders.dto.OrderDto;
import com.assignment.shop.orders.dto.OrderItemDto;
import com.assignment.shop.products.dto.ProductDto;
import com.assignment.shop.security.dto.AuthResponse;
import com.assignment.shop.security.dto.LoginRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Proves that two orders racing for the last unit of stock cannot both
 * succeed: one placeOrder() call must win and the other must be rejected
 * with 409, instead of both succeeding and leaving quantity negative.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ConcurrentOrderIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String adminToken;
    private String userToken;

    @BeforeEach
    void setup() throws Exception {
        adminToken = loginAndGetToken("admin", "admin123");
        userToken = loginAndGetToken("user", "user123");
    }

    @Test
    @DisplayName("Two concurrent orders for the last unit of stock: exactly one succeeds")
    void whenTwoOrdersRaceForLastUnit_thenOnlyOneSucceeds() throws Exception {
        Long productId = createProductWithStock(1);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CyclicBarrier barrier = new CyclicBarrier(2);

        Callable<Integer> placeOrder = () -> {
            barrier.await();
            return placeOrderFor(productId, 1).getResponse().getStatus();
        };

        try {
            Future<Integer> first = pool.submit(placeOrder);
            Future<Integer> second = pool.submit(placeOrder);

            int statusA = first.get();
            int statusB = second.get();

            long successCount = List.of(statusA, statusB).stream().filter(s -> s == 201).count();
            long conflictCount = List.of(statusA, statusB).stream().filter(s -> s == 409).count();

            assertThat(successCount).isEqualTo(1);
            assertThat(conflictCount).isEqualTo(1);
        } finally {
            pool.shutdown();
        }

        mockMvc.perform(get("/api/products/" + productId)
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(0));
    }

    private Long createProductWithStock(int quantity) throws Exception {
        ProductDto newProduct = ProductDto.builder()
                .name("Concurrency Test Product " + System.nanoTime())
                .description("Used to test optimistic locking on stock")
                .price(new BigDecimal("25.00"))
                .quantity(quantity)
                .build();

        MvcResult result = mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(newProduct)))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readValue(result.getResponse().getContentAsString(), ProductDto.class).getId();
    }

    private MvcResult placeOrderFor(Long productId, int quantity) throws Exception {
        OrderDto orderDto = OrderDto.builder()
                .items(List.of(OrderItemDto.builder()
                        .productId(productId)
                        .quantity(quantity)
                        .build()))
                .build();

        return mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(orderDto)))
                .andReturn();
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        LoginRequest login = new LoginRequest();
        login.setUsername(username);
        login.setPassword(password);

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readValue(result.getResponse().getContentAsString(), AuthResponse.class).getToken();
    }
}
