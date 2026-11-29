
package com.gifttogether.auth.controller;

import com.gifttogether.auth.dto.SignupRequest;
import com.gifttogether.auth.dto.SignupResponse;
import com.gifttogether.auth.dto.LoginRequest;
import com.gifttogether.auth.dto.LoginResponse;
import com.gifttogether.auth.service.AuthService;
import com.gifttogether.auth.limit.AuthLimitConfiguration;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/signup")
    public ResponseEntity<SignupResponse> signup(
            @Valid @RequestBody SignupRequest request
    ) {
        SignupResponse response = authService.signup(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }


    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest request,
            @RequestAttribute(AuthLimitConfiguration.SOURCE) String source
    ) {
        return ResponseEntity.ok(authService.login(request, source));
    }

}
