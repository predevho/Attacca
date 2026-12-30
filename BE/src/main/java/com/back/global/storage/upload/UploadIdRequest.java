package com.back.global.storage.upload;

import jakarta.validation.constraints.NotNull;

/** 올리기를 마친 파일을 사진이나 포스터로 쓰겠다는 요청. */
public record UploadIdRequest(@NotNull Long uploadId) {
}
