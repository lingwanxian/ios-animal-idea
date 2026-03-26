package com.lwx.iosanimalbackend.common;

import com.lwx.iosanimalbackend.auth.AuthService;
import com.lwx.iosanimalbackend.store.AppStore;

import java.time.Instant;

public abstract class BaseApiController {
    protected final AuthService authService;
    protected final AppStore store;

    protected BaseApiController(AuthService authService, AppStore store) {
        this.authService = authService;
        this.store = store;
    }

    protected long requireUserId(String authorization) {
        return authService.requireUserId(authorization);
    }

    protected void requireIdempotencyKey(String method, String path, String idempotencyKey) {
        if ("GET".equalsIgnoreCase(method)) {
            return;
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new ApiException(4002, "Idempotency-Key required");
        }
        String key = path + "::" + idempotencyKey;
        Instant expire = store.idempotencyKeys.get(key);
        if (expire != null && expire.isAfter(Instant.now())) {
            throw new ApiException(4090, "duplicated request");
        }
        store.idempotencyKeys.put(key, Instant.now().plusSeconds(60));
    }
}
