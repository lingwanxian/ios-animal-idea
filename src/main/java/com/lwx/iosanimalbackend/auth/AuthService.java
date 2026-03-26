package com.lwx.iosanimalbackend.auth;

import com.lwx.iosanimalbackend.common.ApiException;
import com.lwx.iosanimalbackend.store.AppStore;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AuthService {
    private final AppStore store;
    private final Map<String, Long> accessTokenMap = new ConcurrentHashMap<>();
    private final Map<String, Long> refreshTokenMap = new ConcurrentHashMap<>();

    public AuthService(AppStore store) {
        this.store = store;
    }

    public synchronized LoginResult login(String code) {
        long userId = findOrCreateUser(code);
        String accessToken = "atk_" + UUID.randomUUID();
        String refreshToken = "rtk_" + UUID.randomUUID();
        accessTokenMap.put(accessToken, userId);
        refreshTokenMap.put(refreshToken, userId);
        return new LoginResult(userId, accessToken, refreshToken);
    }

    private long findOrCreateUser(String code) {
        for (Map.Entry<Long, String> entry : store.userCodeMap.entrySet()) {
            if (entry.getValue().equals(code)) {
                return entry.getKey();
            }
        }
        long newUserId = store.userSeq.incrementAndGet();
        store.userCodeMap.put(newUserId, code);
        store.persist();
        return newUserId;
    }

    public String refresh(String refreshToken) {
        Long userId = refreshTokenMap.get(refreshToken);
        if (userId == null) {
            throw new ApiException(4011, "invalid refresh token");
        }
        String accessToken = "atk_" + UUID.randomUUID();
        accessTokenMap.put(accessToken, userId);
        return accessToken;
    }

    public void logout(String accessToken) {
        accessTokenMap.remove(accessToken);
    }

    public long requireUserId(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new ApiException(4010, "unauthorized");
        }
        String token = authorization.substring("Bearer ".length()).trim();
        Long userId = accessTokenMap.get(token);
        if (userId == null) {
            throw new ApiException(4010, "unauthorized");
        }
        return userId;
    }

    public record LoginResult(long userId, String accessToken, String refreshToken) {
    }
}
