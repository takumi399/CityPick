package com.citypick.controller;

import com.citypick.aop.RateLimit;
import com.citypick.common.ApiResponse;
import com.citypick.domain.dto.LoginRequest;
import com.citypick.domain.dto.RegisterRequest;
import com.citypick.domain.vo.AuthResponseVO;
import com.citypick.domain.vo.UserSummaryVO;
import com.citypick.security.LoginUser;
import com.citypick.security.SecurityUtils;
import com.citypick.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @RateLimit(key = "auth:register", windowSeconds = 60, maxRequests = 15)
    public ApiResponse<AuthResponseVO> register(@Valid @RequestBody RegisterRequest req) {
        return ApiResponse.ok(authService.register(req));
    }

    @PostMapping("/login")
    @RateLimit(key = "auth:login", windowSeconds = 60, maxRequests = 20)
    public ApiResponse<AuthResponseVO> login(@Valid @RequestBody LoginRequest req) {
        return ApiResponse.ok(authService.login(req));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout() {
        LoginUser user = SecurityUtils.requireCurrentUser();
        authService.logout(user);
        return ApiResponse.ok();
    }

    @GetMapping("/me")
    public ApiResponse<UserSummaryVO> me() {
        LoginUser user = SecurityUtils.requireCurrentUser();
        return ApiResponse.ok(authService.getCurrentUserProfile(user.getId()));
    }
}
