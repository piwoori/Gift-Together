package com.gifttogether.auth.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gifttogether.funding.domain.FundingTime;
import com.gifttogether.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
@SpringBootTest(properties = {
        "auth.source.mode=direct",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.clean-disabled=true",
        "spring.sql.init.mode=never",
        "jwt.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
})
@AutoConfigureMockMvc
class RegistrationPostgresTest {
    @Container
    static final PostgreSQLContainer<?> DATABASE = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("gift_pr10_registration");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", DATABASE::getJdbcUrl);
        registry.add("spring.datasource.username", DATABASE::getUsername);
        registry.add("spring.datasource.password", DATABASE::getPassword);
        registry.add("spring.flyway.url", DATABASE::getJdbcUrl);
        registry.add("spring.flyway.user", DATABASE::getUsername);
        registry.add("spring.flyway.password", DATABASE::getPassword);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    @MockitoSpyBean PasswordEncoder encoder;

    @Test
    void bothRequestsPassPrecheckAndOnlyOneCommits() throws Exception {
        String email = "race@example.test";
        String password = "race-password";
        var barrier = new CyclicBarrier(2);
        doAnswer(invocation -> {
            // Encoding is reached only after existsByEmail has returned false.
            barrier.await(10, TimeUnit.SECONDS);
            return invocation.callRealMethod();
        }).when(encoder).encode(password);

        var executor = Executors.newFixedThreadPool(2);
        MvcResult first;
        MvcResult second;
        try {
            var a = executor.submit(() -> signup(email, password));
            var b = executor.submit(() -> signup("RACE@example.test", password));
            first = a.get(20, TimeUnit.SECONDS);
            second = b.get(20, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }
        assertThat(new int[]{first.getResponse().getStatus(), second.getResponse().getStatus()})
                .containsExactlyInAnyOrder(201, 409);
        var duplicate = first.getResponse().getStatus() == 409 ? first : second;
        var expected = json.readTree("{\"code\":\"EMAIL_ALREADY_EXISTS\",\"message\":\"이미 가입된 이메일입니다.\"}");
        assertThat(json.readTree(duplicate.getResponse().getContentAsByteArray())).isEqualTo(expected);
        assertThat(json.readTree(signup(email, password).getResponse().getContentAsByteArray())).isEqualTo(expected);
        assertThat(jdbc.queryForObject("select count(*) from users where email = ?", Long.class, email)).isEqualTo(1);
        login(email, password);
    }

    @Test
    void storesFiveHundredSupplementaryCodePointsAndRejectsOverflow() throws Exception {
        String email = "message@example.test";
        assertThat(signup(email, "test-password").getResponse().getStatus()).isEqualTo(201);
        long user = users.findByEmail(email).orElseThrow().getId();
        long product = jdbc.queryForObject("insert into products (name, price) values ('test', 1000) returning id", Long.class);
        String token = login(email, "test-password");
        mvc.perform(post("/api/wishlist").header("Authorization", "Bearer " + token)
                .contentType("application/json").content(json.writeValueAsBytes(Map.of("productId", product))))
                .andExpect(status().isCreated());

        String deadline = FundingTime.now().plusHours(1).withNano(0).toString();
        for (String unit : new String[]{"a", "한", "😀"}) {
            for (int size : new int[]{499, 500, 501}) {
                String message = unit.repeat(size);
                var result = mvc.perform(post("/api/fundings").header("Authorization", "Bearer " + token)
                        .contentType("application/json").content(json.writeValueAsBytes(Map.of(
                                "productId", product, "expiredAt", deadline, "message", message))));
                if (size <= 500) {
                    result.andExpect(status().isCreated());
                    assertThat(jdbc.queryForObject("select count(*) from fundings where receiver_id = ? and message = ?",
                            Long.class, user, message)).isEqualTo(1);
                } else {
                    result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
                }
            }
        }
        for (String message : new String[]{null, "", "   ", "a한😀".repeat(166) + "a😀"}) {
            var request = new java.util.HashMap<String, Object>();
            request.put("productId", product);
            request.put("expiredAt", deadline);
            request.put("message", message);
            mvc.perform(post("/api/fundings").header("Authorization", "Bearer " + token)
                    .contentType("application/json").content(json.writeValueAsBytes(request)))
                    .andExpect(status().isCreated());
        }
        assertThat(jdbc.queryForObject("select count(*) from fundings where receiver_id = ?", Long.class, user))
                .isEqualTo(10);
    }

    @Test
    void rejectedSignupDoesNotHashOrInsertAndStillConsumesSourceBudget() throws Exception {
        String rejected = "한".repeat(25);
        String email = "rejected@example.test";
        var payload = json.writeValueAsBytes(Map.of("email", email, "password", rejected, "nickname", "Test"));
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/api/auth/signup").with(request -> {
                        request.setRemoteAddr("192.0.2.9");
                        return request;
                    }).contentType("application/json").content(payload))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        }
        mvc.perform(post("/api/auth/signup").with(request -> {
                    request.setRemoteAddr("192.0.2.9");
                    return request;
                }).contentType("application/json").content("{"))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED"))
                .andExpect(header().exists("Retry-After"));
        verify(encoder, never()).encode(rejected);
        assertThat(users.existsByEmail(email)).isFalse();
    }

    @Test
    void preservesExistingSignupPayloadErrorsAndBadCredentials() throws Exception {
        for (String body : new String[]{"", "{", "[]",
                "{\"email\":{},\"nickname\":\"test\",\"password\":\"test-password\"}"}) {
            mvc.perform(post("/api/auth/signup").with(request -> {
                        request.setRemoteAddr("192.0.2.10");
                        return request;
                    }).contentType("application/json").content(body))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/auth/signup").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        mvc.perform(post("/api/auth/login").contentType("application/json")
                        .content("{\"email\":\"absent@example.test\",\"password\":\"test-password\"}"))
                .andExpect(status().isUnauthorized());
    }

    private MvcResult signup(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/signup").contentType("application/json").content(json.writeValueAsBytes(
                Map.of("email", email, "password", password, "nickname", "Test")))).andReturn();
    }

    private String login(String email, String password) throws Exception {
        var result = mvc.perform(post("/api/auth/login").contentType("application/json")
                .content(json.writeValueAsBytes(Map.of("email", email, "password", password))))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(result.getResponse().getContentAsByteArray()).get("accessToken").asText();
    }
}
