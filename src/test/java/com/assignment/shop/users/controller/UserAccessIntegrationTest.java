package com.assignment.shop.users.controller;

import com.assignment.shop.security.dto.AuthResponse;
import com.assignment.shop.security.dto.LoginRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class UserAccessIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void anonymousCallerCannotCreateUser() throws Exception {
        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newUser("intruder", "ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void regularUserCannotCreateUser() throws Exception {
        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + login("user", "user123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newUser("sidekick", "ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCreatesUserAndPasswordIsNotReturned() throws Exception {
        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + login("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newUser("auditor", "USER")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("auditor"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void healthIsPublicButMetricsNeedLogin() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isForbidden());
    }

    private String newUser(String username, String role) {
        return """
                {"username": "%s", "password": "secret123", "email": "%s@shop.test", "role": "%s"}
                """.formatted(username, username, role);
    }

    private String login(String username, String password) throws Exception {
        LoginRequest request = new LoginRequest();
        request.setUsername(username);
        request.setPassword(password);

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readValue(result.getResponse().getContentAsString(), AuthResponse.class).getToken();
    }
}
