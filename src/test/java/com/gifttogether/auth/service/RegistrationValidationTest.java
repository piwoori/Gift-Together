package com.gifttogether.auth.service;

import com.gifttogether.auth.dto.LoginRequest;
import com.gifttogether.auth.dto.SignupRequest;
import com.gifttogether.auth.jwt.JwtTokenProvider;
import com.gifttogether.auth.limit.AuthRateLimiter;
import com.gifttogether.common.exception.BadRequestException;
import com.gifttogether.user.domain.User;
import com.gifttogether.user.repository.UserRepository;
import jakarta.validation.Validation;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.sql.SQLException;
import java.util.Locale;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class RegistrationValidationTest {
    private final RegistrationWriter writer = mock(RegistrationWriter.class);
    private final UserRepository users = mock(UserRepository.class);
    private final AuthRateLimiter limiter = mock(AuthRateLimiter.class);
    private final BCryptPasswordEncoder encoder = spy(new BCryptPasswordEncoder());
    private final AuthService service = new AuthService(mock(JwtTokenProvider.class), users, encoder, limiter, writer);

    @ParameterizedTest
    @CsvSource({
            "23505,uk6dotkott2kjsp8vw4d0m25fb7,true", "23505,users_pkey,false",
            "23505,,false", "23503,uk6dotkott2kjsp8vw4d0m25fb7,false",
            "23502,uk6dotkott2kjsp8vw4d0m25fb7,false", "22001,,false", "08006,,false"
    })
    void matchesOnlyStructuredEmailViolation(String state, String constraint, boolean expected) {
        var violation = new ConstraintViolationException("test", new SQLException("test", state), constraint);
        assertThat(RegistrationWriter.isEmailConflict(new RuntimeException(new RuntimeException(violation))))
                .isEqualTo(expected);
        assertThat(RegistrationWriter.isEmailConflict(new RuntimeException("23505 uk6dotkott2kjsp8vw4d0m25fb7")))
                .isFalse();
    }

    @Test
    void letsAnUnrelatedPersistenceFailurePropagate() {
        var request = new SignupRequest("name", "user@example.test", "test-password");
        var failure = new RuntimeException(new SQLException("test", "08006"));
        when(writer.create(request, request.email())).thenThrow(failure);
        assertThatThrownBy(() -> service.signup(request)).isSameAs(failure);
    }

    @Test
    @ResourceLock("default-locale")
    void checksNormalizedCodePointLengthAndKeepsDefaultLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.ENGLISH);
            for (int length : new int[]{99, 100, 101}) {
                String email = "x@" + "a".repeat(length - 7) + ".test";
                var request = new SignupRequest("name", " " + email.toUpperCase(Locale.ROOT) + " ", "password");
                if (length <= 100) {
                    service.signup(request);
                    verify(writer).create(request, email);
                } else {
                    assertThatThrownBy(() -> service.signup(request)).isInstanceOf(BadRequestException.class);
                    verify(writer, never()).create(eq(request), anyString());
                }
            }
            var expansion = new SignupRequest("name", "İ@" + "a".repeat(93) + ".test", "password");
            assertThatThrownBy(() -> service.signup(expansion)).isInstanceOf(BadRequestException.class);

            Locale.setDefault(Locale.forLanguageTag("tr"));
            assertThat(AuthService.normalizeEmail(" I@EXAMPLE.TEST ")).isEqualTo("ı@example.test");
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void verifiesLongLoginAgainstCompatibleHashAndSharesNormalizedAccountKey() {
        String prefix = "a".repeat(72);
        String legacyHash = new BCryptPasswordEncoder().encode(prefix);
        String candidate = prefix + "b";
        when(users.findByEmail("user@example.test")).thenReturn(Optional.of(new User("name", "user@example.test", legacyHash)));

        service.login(new LoginRequest(" USER@example.test ", candidate), "source");

        var order = inOrder(limiter, users, encoder);
        order.verify(limiter).checkLoginAccount("source", "user@example.test");
        order.verify(users).findByEmail("user@example.test");
        order.verify(encoder).matches(candidate, legacyHash);
    }

    @Test
    void checksUtf8BoundariesBeforeInvokingWriter() {
        for (String password : new String[]{"a".repeat(71), "a".repeat(72), "한".repeat(24),
                "😀".repeat(18), "한".repeat(23) + "ab", "한".repeat(23) + "abc"}) {
            var request = new SignupRequest("name", "user@example.test", password);
            service.signup(request);
            verify(writer).create(request, "user@example.test");
        }
        for (String password : new String[]{"a".repeat(73), "한".repeat(25), "😀".repeat(19), "한".repeat(23) + "abcd"}) {
            var request = new SignupRequest("name", "user@example.test", password);
            assertThatThrownBy(() -> service.signup(request)).isInstanceOf(BadRequestException.class);
            verify(writer, never()).create(eq(request), anyString());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "        ", "1234567"})
    void dtoStillRejectsBlankAndShortPasswords(String password) {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertThat(factory.getValidator().validate(new SignupRequest("name", "user@example.test", password)))
                    .anyMatch(violation -> violation.getPropertyPath().toString().equals("password"));
        }
    }
    @Test
    void retainsNicknameUtf16AndOriginalEmailValidation() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            for (String nickname : new String[]{"한".repeat(49), "한".repeat(50), "😀".repeat(25), " mixed 😀 "}) {
                assertThat(validator.validate(new SignupRequest(nickname, "user@example.test", "password"))).isEmpty();
            }
            for (String nickname : new String[]{"", "   ", "한".repeat(51), "😀".repeat(25) + "a"}) {
                assertThat(validator.validate(new SignupRequest(nickname, "user@example.test", "password")))
                        .anyMatch(violation -> violation.getPropertyPath().toString().equals("nickname"));
            }
            for (String email : new String[]{"", "   ", "not-an-email", " user@example.test "}) {
                assertThat(validator.validate(new SignupRequest("name", email, "password")))
                        .anyMatch(violation -> violation.getPropertyPath().toString().equals("email"));
            }
        }
    }
}
