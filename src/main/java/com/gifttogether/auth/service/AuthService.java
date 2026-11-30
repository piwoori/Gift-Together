
package com.gifttogether.auth.service;

import com.gifttogether.auth.dto.LoginRequest;
import com.gifttogether.auth.dto.LoginResponse;
import com.gifttogether.auth.jwt.JwtTokenProvider;
import com.gifttogether.auth.limit.AuthRateLimiter;
import com.gifttogether.auth.dto.SignupRequest;
import com.gifttogether.auth.dto.SignupResponse;
import com.gifttogether.common.exception.BadRequestException;
import com.gifttogether.user.domain.User;
import com.gifttogether.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;

import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final JwtTokenProvider jwtTokenProvider;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthRateLimiter rateLimiter;

    private final RegistrationWriter registrationWriter;

    public SignupResponse signup(SignupRequest request) {

        String email = normalizeEmail(request.email());
        if (email.codePointCount(0, email.length()) > 100) {
            throw new BadRequestException("이메일은 100자 이하여야 합니다.");
        }
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BadRequestException("비밀번호는 UTF-8 기준 72바이트 이하여야 합니다.");
        }

        try {
            return registrationWriter.create(request, email);
        } catch (RuntimeException e) {
            if (RegistrationWriter.isEmailConflict(e)) {
                throw RegistrationWriter.emailAlreadyExists();
            }
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request, String source) {

        String email = normalizeEmail(request.email());

        rateLimiter.checkLoginAccount(source, email);
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(
                        UNAUTHORIZED,
                        "이메일 또는 비밀번호가 올바르지 않습니다."
                ));

        if (user.getPasswordHash() == null ||
                !passwordEncoder.matches(
                        request.password(),
                        user.getPasswordHash()
                )) {
            throw new ResponseStatusException(
                    UNAUTHORIZED,
                    "이메일 또는 비밀번호가 올바르지 않습니다."
            );
        }

        String accessToken =
                jwtTokenProvider.createAccessToken(user.getId());

        return new LoginResponse(
                accessToken,
                "Bearer",
                user.getId(),
                user.getNickname()
        );
    }

    static String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }
}
