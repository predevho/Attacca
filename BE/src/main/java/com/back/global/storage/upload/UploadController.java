package com.back.global.storage.upload;

import com.back.global.common.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 파일 올리기. 주소를 받아 저장소에 직접 올리고, 다 올렸다고 알린다. */
@RestController
@RequestMapping("/api/v1/uploads")
@RequiredArgsConstructor
public class UploadController {

    private final UploadService uploadService;

    @PostMapping
    public ApiResponse<UploadResponse> start(@AuthenticationPrincipal Long memberId,
            @Valid @RequestBody UploadRequest request) {
        return ApiResponse.success(uploadService.start(memberId, request));
    }

    @PostMapping("/{id}/complete")
    public ApiResponse<Void> complete(@AuthenticationPrincipal Long memberId, @PathVariable Long id) {
        uploadService.complete(memberId, id);
        return ApiResponse.success();
    }
}
