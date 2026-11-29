package com.gifttogether.auth.limit;

import com.gifttogether.auth.controller.AuthController;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class AuthLimitConfiguration implements WebMvcConfigurer {
    public static final String SOURCE = "com.gifttogether.auth.source";
    private final AuthRequestSource source;
    private final AuthRateLimiter limiter;

    AuthLimitConfiguration(AuthRequestSource source, AuthRateLimiter limiter) {
        this.source = source;
        this.limiter = limiter;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                if (handler instanceof HandlerMethod method && method.getBeanType() == AuthController.class
                        && "POST".equals(request.getMethod())) {
                    String verified = source.resolve(request);
                    limiter.checkSource("login".equals(method.getMethod().getName()), verified);
                    request.setAttribute(SOURCE, verified);
                }
                return true;
            }
        });
    }
}
