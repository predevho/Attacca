package com.back.global.storage.adapter;

import java.util.Optional;

/**
 * 파일 저장소. 파일 내용은 서버를 거치지 않고 브라우저가 직접 올린다. DB는 알지 못한다.
 *
 * <p>올린 파일은 먼저 공개하지 않는 자리에 놓이고, {@link #publish}가 확인을 마친 파일만 공개하는 자리로 옮긴다.
 * 여기서 받는 key는 모두 공개하는 자리의 key다.
 */
public interface FileStorage {

    /** 이 형식과 크기의 파일만, 짧은 시간 안에 한 번만 올릴 수 있는 주소를 만든다. */
    UploadTicket issueUpload(String key, String contentType, long size);

    /** 올라왔지만 아직 공개하지 않은 파일의 실제 크기와 앞부분. 아직 올라오지 않았으면 비어 있다. */
    Optional<UploadedFile> findUploaded(String key);

    /** 올라온 파일을 공개한다. 여러 번 불러도 결과가 같다. */
    void publish(String key, String contentType);

    /** 공개한 파일을 지운다. 이미 없어도 예외를 던지지 않는다(멱등). */
    void delete(String key);

    /** key의 공개 주소를 만든다. */
    String getUrl(String key);
}
