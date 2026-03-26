package com.lwx.iosanimalbackend.anniversary;

import com.lwx.iosanimalbackend.auth.AuthService;
import com.lwx.iosanimalbackend.common.ApiException;
import com.lwx.iosanimalbackend.common.ApiResponse;
import com.lwx.iosanimalbackend.common.BaseApiController;
import com.lwx.iosanimalbackend.store.AppStore;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1")
public class AnniversaryController extends BaseApiController {

    public AnniversaryController(AuthService authService, AppStore store) {
        super(authService, store);
    }

    @PostMapping("/anniversaries")
    public ApiResponse<AnniversaryResponse> create(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody UpsertAnniversaryRequest body
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        long userId = requireUserId(authorization);
        AppStore.Anniversary anniversary = new AppStore.Anniversary();
        anniversary.id = store.anniversarySeq.incrementAndGet();
        apply(anniversary, body);
        store.anniversaryList(userId).add(anniversary);
        store.persist();
        return ApiResponse.ok(toResponse(anniversary));
    }

    @PutMapping("/anniversaries/{id}")
    public ApiResponse<AnniversaryResponse> update(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @PathVariable long id,
            @RequestBody UpsertAnniversaryRequest body
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        long userId = requireUserId(authorization);
        AppStore.Anniversary anniversary = findAnniversary(userId, id);
        apply(anniversary, body);
        store.persist();
        return ApiResponse.ok(toResponse(anniversary));
    }

    @DeleteMapping("/anniversaries/{id}")
    public ApiResponse<Void> delete(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @PathVariable long id
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        long userId = requireUserId(authorization);
        store.anniversaryList(userId).removeIf(it -> it.id == id);
        store.prepList(userId).removeIf(it -> it.anniversaryId == id);
        store.persist();
        return ApiResponse.ok();
    }

    @GetMapping("/anniversaries")
    public ApiResponse<List<AnniversaryResponse>> list(@RequestHeader("Authorization") String authorization) {
        long userId = requireUserId(authorization);
        List<AnniversaryResponse> list = store.anniversaryList(userId).stream().map(this::toResponse).toList();
        return ApiResponse.ok(list);
    }

    @GetMapping("/anniversaries/{id}")
    public ApiResponse<AnniversaryResponse> detail(
            @RequestHeader("Authorization") String authorization,
            @PathVariable long id
    ) {
        long userId = requireUserId(authorization);
        return ApiResponse.ok(toResponse(findAnniversary(userId, id)));
    }

    @PostMapping("/anniversaries/{id}/prep-items")
    public ApiResponse<PrepItemResponse> createPrep(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @PathVariable long id,
            @RequestBody UpsertPrepItemRequest body
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        long userId = requireUserId(authorization);
        findAnniversary(userId, id);
        AppStore.PrepItem item = new AppStore.PrepItem();
        item.id = store.prepSeq.incrementAndGet();
        item.anniversaryId = id;
        item.title = body.title();
        item.content = body.content();
        item.status = body.status() == null ? "todo" : body.status();
        item.updatedAt = OffsetDateTime.now();
        store.prepList(userId).add(item);
        store.persist();
        return ApiResponse.ok(toResponse(item));
    }

    @PutMapping("/prep-items/{id}")
    public ApiResponse<PrepItemResponse> updatePrep(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @PathVariable long id,
            @RequestBody UpsertPrepItemRequest body
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        long userId = requireUserId(authorization);
        AppStore.PrepItem item = findPrep(userId, id);
        item.title = body.title();
        item.content = body.content();
        item.status = body.status() == null ? item.status : body.status();
        item.updatedAt = OffsetDateTime.now();
        store.persist();
        return ApiResponse.ok(toResponse(item));
    }

    @DeleteMapping("/prep-items/{id}")
    public ApiResponse<Void> deletePrep(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @PathVariable long id
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        long userId = requireUserId(authorization);
        store.prepList(userId).removeIf(it -> it.id == id);
        store.persist();
        return ApiResponse.ok();
    }

    @PatchMapping("/prep-items/{id}/status")
    public ApiResponse<PrepItemResponse> patchPrepStatus(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @PathVariable long id,
            @RequestBody PatchStatusRequest body
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        long userId = requireUserId(authorization);
        AppStore.PrepItem item = findPrep(userId, id);
        item.status = body.status();
        item.updatedAt = OffsetDateTime.now();
        store.persist();
        return ApiResponse.ok(toResponse(item));
    }

    @GetMapping("/anniversaries/{id}/prep-items")
    public ApiResponse<List<PrepItemResponse>> listPrep(
            @RequestHeader("Authorization") String authorization,
            @PathVariable long id
    ) {
        long userId = requireUserId(authorization);
        List<PrepItemResponse> list = store.prepList(userId).stream()
                .filter(it -> it.anniversaryId == id)
                .map(this::toResponse)
                .toList();
        return ApiResponse.ok(list);
    }

    private AppStore.Anniversary findAnniversary(long userId, long id) {
        Optional<AppStore.Anniversary> item = store.anniversaryList(userId).stream().filter(it -> it.id == id).findFirst();
        return item.orElseThrow(() -> new ApiException(4040, "anniversary not found"));
    }

    private AppStore.PrepItem findPrep(long userId, long id) {
        Optional<AppStore.PrepItem> item = store.prepList(userId).stream().filter(it -> it.id == id).findFirst();
        return item.orElseThrow(() -> new ApiException(4040, "prep item not found"));
    }

    private void apply(AppStore.Anniversary anniversary, UpsertAnniversaryRequest body) {
        anniversary.name = body.name();
        anniversary.targetDate = body.targetDate();
        anniversary.type = body.type();
        anniversary.note = body.note();
        anniversary.remindRule = body.remindRule();
    }

    private AnniversaryResponse toResponse(AppStore.Anniversary anniversary) {
        long days = ChronoUnit.DAYS.between(LocalDate.now(), anniversary.targetDate);
        String countdownText = days > 0 ? "in " + days + " days" : (days == 0 ? "today" : "past " + Math.abs(days) + " days");
        return new AnniversaryResponse(anniversary.id, anniversary.name, anniversary.targetDate, anniversary.type,
                anniversary.note, anniversary.remindRule, countdownText);
    }

    private PrepItemResponse toResponse(AppStore.PrepItem item) {
        return new PrepItemResponse(item.id, item.anniversaryId, item.title, item.content, item.status, item.updatedAt);
    }

    public record UpsertAnniversaryRequest(String name,
                                           @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate targetDate,
                                           String type,
                                           String note,
                                           String remindRule) {
    }

    public record AnniversaryResponse(long id, String name, LocalDate targetDate, String type,
                                      String note, String remindRule, String countdownText) {
    }

    public record UpsertPrepItemRequest(String title, String content, String status) {
    }

    public record PatchStatusRequest(String status) {
    }

    public record PrepItemResponse(long id, long anniversaryId, String title, String content, String status,
                                   OffsetDateTime updatedAt) {
    }
}
