package com.lwx.iosanimalbackend.fun;

import com.lwx.iosanimalbackend.auth.AuthService;
import com.lwx.iosanimalbackend.common.ApiException;
import com.lwx.iosanimalbackend.common.ApiResponse;
import com.lwx.iosanimalbackend.common.BaseApiController;
import com.lwx.iosanimalbackend.store.AppStore;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1/fun")
public class FunController extends BaseApiController {

    public FunController(AuthService authService, AppStore store) {
        super(authService, store);
    }

    @PostMapping("/sessions")
    public ApiResponse<SessionResponse> createSession(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody CreateSessionRequest body
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        long userId = requireUserId(authorization);
        if (!List.of("color_walk", "animal_naming").contains(body.mode())) {
            throw new ApiException(4001, "invalid mode");
        }
        if ("color_walk".equals(body.mode()) && (body.themeColor() == null || body.themeColor().isBlank())) {
            throw new ApiException(4001, "themeColor required for color_walk");
        }
        AppStore.FunSession session = new AppStore.FunSession();
        session.id = store.sessionSeq.incrementAndGet();
        session.mode = body.mode();
        session.themeColor = body.themeColor();
        session.sessionDate = LocalDate.now();
        session.status = "active";
        store.sessionList(userId).add(session);
        store.persist();
        return ApiResponse.ok(toResponse(session));
    }

    @GetMapping("/sessions")
    public ApiResponse<List<SessionResponse>> listSessions(@RequestHeader("Authorization") String authorization) {
        long userId = requireUserId(authorization);
        return ApiResponse.ok(store.sessionList(userId).stream().map(this::toResponse).toList());
    }

    @GetMapping("/sessions/{id}")
    public ApiResponse<SessionDetailResponse> detail(
            @RequestHeader("Authorization") String authorization,
            @PathVariable long id
    ) {
        long userId = requireUserId(authorization);
        AppStore.FunSession session = findSession(userId, id);
        List<RecordResponse> records = store.recordList(id).stream().map(this::toRecord).toList();
        return ApiResponse.ok(new SessionDetailResponse(toResponse(session), records));
    }

    @PostMapping("/sessions/{id}/records")
    public ApiResponse<RecordResponse> createRecord(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @PathVariable long id,
            @RequestBody UpsertRecordRequest body
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        long userId = requireUserId(authorization);
        findSession(userId, id);
        AppStore.FunRecord record = new AppStore.FunRecord();
        record.id = store.recordSeq.incrementAndGet();
        record.sessionId = id;
        record.recordTitle = body.recordTitle();
        record.recordText = body.recordText();
        record.recordTime = body.recordTime() == null ? OffsetDateTime.now() : body.recordTime();
        store.recordList(id).add(record);
        store.persist();
        return ApiResponse.ok(toRecord(record));
    }

    @PutMapping("/records/{id}")
    public ApiResponse<RecordResponse> updateRecord(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @PathVariable long id,
            @RequestBody UpsertRecordRequest body
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        long userId = requireUserId(authorization);
        AppStore.FunRecord record = findRecord(userId, id);
        record.recordTitle = body.recordTitle();
        record.recordText = body.recordText();
        record.recordTime = body.recordTime() == null ? record.recordTime : body.recordTime();
        store.persist();
        return ApiResponse.ok(toRecord(record));
    }

    @DeleteMapping("/records/{id}")
    public ApiResponse<Void> deleteRecord(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @PathVariable long id
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        long userId = requireUserId(authorization);
        AppStore.FunRecord record = findRecord(userId, id);
        store.recordList(record.sessionId).removeIf(it -> it.id == id);
        store.persist();
        return ApiResponse.ok();
    }

    private AppStore.FunSession findSession(long userId, long id) {
        Optional<AppStore.FunSession> item = store.sessionList(userId).stream().filter(it -> it.id == id).findFirst();
        return item.orElseThrow(() -> new ApiException(4040, "session not found"));
    }

    private AppStore.FunRecord findRecord(long userId, long recordId) {
        List<Long> sessionIds = store.sessionList(userId).stream().map(it -> it.id).toList();
        for (Long sessionId : sessionIds) {
            Optional<AppStore.FunRecord> found = store.recordList(sessionId).stream().filter(it -> it.id == recordId).findFirst();
            if (found.isPresent()) {
                return found.get();
            }
        }
        throw new ApiException(4040, "record not found");
    }

    private SessionResponse toResponse(AppStore.FunSession item) {
        return new SessionResponse(item.id, item.mode, item.themeColor, item.sessionDate, item.status);
    }

    private RecordResponse toRecord(AppStore.FunRecord item) {
        return new RecordResponse(item.id, item.sessionId, item.recordTitle, item.recordText, item.recordTime);
    }

    public record CreateSessionRequest(String mode, String themeColor) {
    }

    public record SessionResponse(long id, String mode, String themeColor, LocalDate sessionDate, String status) {
    }

    public record SessionDetailResponse(SessionResponse session, List<RecordResponse> records) {
    }

    public record UpsertRecordRequest(String recordTitle, String recordText, OffsetDateTime recordTime) {
    }

    public record RecordResponse(long id, long sessionId, String recordTitle, String recordText, OffsetDateTime recordTime) {
    }
}
