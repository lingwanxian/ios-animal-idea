package com.lwx.iosanimalbackend.auth;

import com.lwx.iosanimalbackend.common.ApiException;
import com.lwx.iosanimalbackend.common.ApiResponse;
import com.lwx.iosanimalbackend.store.AppStore;
import jakarta.validation.constraints.NotBlank;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@Validated
public class AuthController {
    private final AuthService authService;
    private final AppStore store;

    public AuthController(AuthService authService, AppStore store) {
        this.authService = authService;
        this.store = store;
    }

    @PostMapping("/wechat/login")
    public ApiResponse<LoginResponse> login(@RequestBody LoginRequest request) {
        if (request.code() == null || request.code().isBlank()) {
            throw new ApiException(4001, "code required");
        }
        AuthService.LoginResult result = authService.login(request.code());
        boolean needSelectAnimal = !store.userCurrentAnimal.containsKey(result.userId());
        return ApiResponse.ok(new LoginResponse(result.userId(), result.accessToken(), result.refreshToken(), needSelectAnimal));
    }

    @PostMapping("/refresh")
    public ApiResponse<RefreshResponse> refresh(@RequestBody RefreshRequest request) {
        if (request.refreshToken() == null || request.refreshToken().isBlank()) {
            throw new ApiException(4001, "refreshToken required");
        }
        return ApiResponse.ok(new RefreshResponse(authService.refresh(request.refreshToken())));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@RequestHeader("Authorization") String authorization) {
        String token = authorization.replace("Bearer", "").trim();
        authService.logout(token);
        return ApiResponse.ok();
    }

    public record LoginRequest(@NotBlank String code, String nickname, String avatarUrl) {
    }

    public record LoginResponse(long userId, String accessToken, String refreshToken, boolean needSelectAnimal) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record RefreshResponse(String accessToken) {
    }
}
