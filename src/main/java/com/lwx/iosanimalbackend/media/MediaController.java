package com.lwx.iosanimalbackend.media;

import com.lwx.iosanimalbackend.auth.AuthService;
import com.lwx.iosanimalbackend.common.ApiException;
import com.lwx.iosanimalbackend.common.ApiResponse;
import com.lwx.iosanimalbackend.common.BaseApiController;
import com.lwx.iosanimalbackend.store.AppStore;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/media")
public class MediaController extends BaseApiController {

    public MediaController(AuthService authService, AppStore store) {
        super(authService, store);
    }

    @PostMapping("/upload-ticket")
    public ApiResponse<UploadTicketResponse> ticket(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody UploadTicketRequest body
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        requireUserId(authorization);
        String fileKey = "mvp/" + UUID.randomUUID() + "-" + body.fileName();
        String uploadUrl = "https://example-upload.local/" + fileKey;
        return ApiResponse.ok(new UploadTicketResponse(fileKey, uploadUrl, "PUT"));
    }

    @PostMapping("/confirm")
    public ApiResponse<MediaResponse> confirm(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody ConfirmRequest body
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        long userId = requireUserId(authorization);
        AppStore.MediaAsset media = new AppStore.MediaAsset();
        media.id = store.mediaSeq.incrementAndGet();
        media.bizType = body.bizType();
        media.bizId = body.bizId();
        media.fileKey = body.fileKey();
        media.fileUrl = body.fileUrl();
        media.status = "active";
        store.mediaById.put(media.id, media);
        store.persist();
        return ApiResponse.ok(new MediaResponse(media.id, userId, media.bizType, media.bizId, media.fileKey, media.fileUrl, media.status));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(
            HttpServletRequest request,
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @PathVariable long id
    ) {
        requireIdempotencyKey(request.getMethod(), request.getRequestURI(), idempotencyKey);
        requireUserId(authorization);
        AppStore.MediaAsset media = store.mediaById.get(id);
        if (media == null) {
            throw new ApiException(4040, "media not found");
        }
        media.status = "deleted";
        store.persist();
        return ApiResponse.ok();
    }

    public record UploadTicketRequest(String fileName, String contentType) {
    }

    public record UploadTicketResponse(String fileKey, String uploadUrl, String method) {
    }

    public record ConfirmRequest(String bizType, long bizId, String fileKey, String fileUrl) {
    }

    public record MediaResponse(long id, long userId, String bizType, long bizId, String fileKey, String fileUrl, String status) {
    }
}
