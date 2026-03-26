package com.lwx.iosanimalbackend.schedule;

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
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1/schedule")
public class ScheduleController extends BaseApiController {

    public ScheduleController(AuthService authService, AppStore store) {
        super(authService, store);
    }

    @PostMapping("/tasks")
    public ApiResponse<TaskResponse> create(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody UpsertTaskRequest body
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        long userId = requireUserId(authorization);
        AppStore.ScheduleTask task = new AppStore.ScheduleTask();
        task.id = store.scheduleSeq.incrementAndGet();
        apply(task, body);
        store.scheduleList(userId).add(task);
        store.persist();
        return ApiResponse.ok(toResponse(task));
    }

    @PutMapping("/tasks/{id}")
    public ApiResponse<TaskResponse> update(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @PathVariable long id,
            @RequestBody UpsertTaskRequest body
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        long userId = requireUserId(authorization);
        AppStore.ScheduleTask task = findTask(userId, id);
        apply(task, body);
        store.persist();
        return ApiResponse.ok(toResponse(task));
    }

    @DeleteMapping("/tasks/{id}")
    public ApiResponse<Void> delete(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @PathVariable long id
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        long userId = requireUserId(authorization);
        store.scheduleList(userId).removeIf(it -> it.id == id);
        store.persist();
        return ApiResponse.ok();
    }

    @PatchMapping("/tasks/{id}/complete")
    public ApiResponse<TaskResponse> complete(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @PathVariable long id,
            @RequestBody CompleteRequest body
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        long userId = requireUserId(authorization);
        AppStore.ScheduleTask task = findTask(userId, id);
        task.completed = body.completed();
        store.persist();
        return ApiResponse.ok(toResponse(task));
    }

    @GetMapping("/timeline")
    public ApiResponse<TimelineResponse> timeline(
            @RequestHeader("Authorization") String authorization,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam String scale,
            @RequestParam(defaultValue = "Asia/Shanghai") String timezone
    ) {
        long userId = requireUserId(authorization);
        String scaleValue = scale.toLowerCase();
        if (!List.of("day", "month", "year").contains(scaleValue)) {
            throw new ApiException(4001, "scale must be day|month|year");
        }

        List<TaskResponse> list = store.scheduleList(userId).stream()
                .sorted(Comparator.comparing(it -> it.startTime))
                .map(this::toResponse)
                .toList();
        return ApiResponse.ok(new TimelineResponse(date.toString(), scaleValue, timezone, list));
    }

    private AppStore.ScheduleTask findTask(long userId, long id) {
        Optional<AppStore.ScheduleTask> task = store.scheduleList(userId).stream().filter(it -> it.id == id).findFirst();
        return task.orElseThrow(() -> new ApiException(4040, "task not found"));
    }

    private void apply(AppStore.ScheduleTask task, UpsertTaskRequest body) {
        task.title = body.title();
        task.note = body.note();
        task.startTime = body.startTime();
        task.endTime = body.endTime();
        task.allDay = body.allDay();
        task.timezone = body.timezone() == null ? "Asia/Shanghai" : body.timezone();
    }

    private TaskResponse toResponse(AppStore.ScheduleTask task) {
        return new TaskResponse(task.id, task.title, task.note, task.startTime, task.endTime, task.allDay, task.completed, task.timezone);
    }

    public record UpsertTaskRequest(String title, String note, OffsetDateTime startTime, OffsetDateTime endTime, boolean allDay, String timezone) {
    }

    public record CompleteRequest(boolean completed) {
    }

    public record TaskResponse(long id, String title, String note, OffsetDateTime startTime, OffsetDateTime endTime,
                               boolean allDay, boolean completed, String timezone) {
    }

    public record TimelineResponse(String date, String scale, String timezone, List<TaskResponse> items) {
    }
}
