package com.back.global.storage.adapter;

import java.util.Map;

/** 파일을 올릴 주소와, PUT 요청에 그대로 붙여야 하는 헤더. 주소를 아는 사람은 올릴 수 있으므로 로그에 남기지 않는다. */
public record UploadTicket(String url, Map<String, String> headers) {

    @Override
    public String toString() {
        return "UploadTicket[url=(숨김)]";
    }
}
