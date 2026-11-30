package com.gifttogether.auth.service;

import com.gifttogether.auth.dto.SignupRequest;
import com.gifttogether.auth.dto.SignupResponse;
import com.gifttogether.common.exception.ConflictException;
import com.gifttogether.user.domain.User;
import com.gifttogether.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.IdentityHashMap;

@Service
@RequiredArgsConstructor
public class RegistrationWriter {

    private static final String EMAIL_CONSTRAINT = "uk6dotkott2kjsp8vw4d0m25fb7";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public SignupResponse create(SignupRequest request, String email) {
        if (userRepository.existsByEmail(email)) {
            throw emailAlreadyExists();
        }

        String passwordHash = passwordEncoder.encode(request.password());
        User saved = userRepository.save(new User(request.nickname().trim(), email, passwordHash));
        return new SignupResponse(saved.getId(), saved.getNickname(), saved.getEmail());
    }

    static ConflictException emailAlreadyExists() {
        return new ConflictException("EMAIL_ALREADY_EXISTS", "이미 가입된 이메일입니다.");
    }

    static boolean isEmailConflict(Throwable failure) {
        var visited = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
        for (Throwable cause = failure; cause != null && visited.add(cause); cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && "23505".equals(violation.getSQLState())
                    && EMAIL_CONSTRAINT.equals(violation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }
}
