package com.back.global.storage.upload;

import com.back.global.storage.adapter.UploadTicket;
import java.util.Map;

/** 브라우저는 {@code url}로 파일을 PUT하면서 {@code headers}를 그대로 붙인다. */
public record UploadResponse(Long uploadId, String url, Map<String, String> headers) {

    static UploadResponse of(Long uploadId, UploadTicket ticket) {
        return new UploadResponse(uploadId, ticket.url(), ticket.headers());
    }
}
