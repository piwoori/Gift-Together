package com.gifttogether.auth.limit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:auth-limit",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "spring.sql.init.mode=never",
        "auth.source.mode=proxy",
        "auth.source.trusted-peers=127.0.0.2",
        "jwt.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
})
@AutoConfigureMockMvc
class AuthLimitApiTest {
    @Autowired MockMvc mvc;

    @Test
    void sourceLimitRunsBeforeParsingTheBody() throws Exception {
        for (int i = 0; i < 30; i++) {
            send("login", "192.0.2.30", "{").andExpect(status().isBadRequest());
        }
        send("login", "192.0.2.30", "{").andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
        send("login", "192.0.2.31", "{").andExpect(status().isBadRequest());
    }

    @Test
    void successfulLoginDoesNotResetTheNormalizedAccountBudget() throws Exception {
        send("signup", "192.0.2.32", """
                {"email":"user@example.test","password":"test-password","nickname":"test"}
                """).andExpect(status().isCreated());
        for (int i = 0; i < 5; i++) {
            send("login", "192.0.2.32", """
                    {"email":"USER@example.test","password":"test-password"}
                    """).andExpect(status().isOk());
        }
        send("login", "192.0.2.32", """
                {"email":"user@example.test","password":"test-password"}
                """).andExpect(status().isTooManyRequests());
        for (int i = 0; i < 5; i++) {
            send("login", "192.0.2.32", """
                    {"email":"absent@example.test","password":"test-password"}
                    """).andExpect(status().isUnauthorized());
        }
        send("login", "192.0.2.32", """
                {"email":"absent@example.test","password":"test-password"}
                """).andExpect(status().isTooManyRequests());
    }

    @Test
    void rejectsUnverifiedSourceBeforeParsingAndKeepsSignupBudgetSeparate() throws Exception {
        mvc.perform(post("/api/auth/signup")
                .header("X-Gift-Together-Client-IP", "192.0.2.40")
                .contentType("application/json").content("{"))
                .andExpect(status().isForbidden())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value("AUTH_SOURCE_UNVERIFIED"));
        for (int i = 0; i < 10; i++) {
            send("signup", "192.0.2.40", "{").andExpect(status().isBadRequest());
        }
        send("signup", "192.0.2.40", "{").andExpect(status().isTooManyRequests());
        send("login", "192.0.2.40", "{").andExpect(status().isBadRequest());
    }

    private ResultActions send(String endpoint, String address, String body) throws Exception {
        return mvc.perform(post("/api/auth/" + endpoint)
                .header("X-Gift-Together-Client-IP", address)
                .with(request -> {
                    request.setRemoteAddr("127.0.0.2");
                    return request;
                }).contentType("application/json").content(body));
    }
}
