package com.back.global.storage.upload;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 올리려는 파일의 이름, 형식, 바이트 크기. */
public record UploadRequest(@NotBlank @Size(max = 255) String name, @NotBlank String contentType, long size) {
}
