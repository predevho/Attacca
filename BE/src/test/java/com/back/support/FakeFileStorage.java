package com.back.support;

import com.back.global.storage.adapter.FileStorage;
import com.back.global.storage.adapter.UploadTicket;
import com.back.global.storage.adapter.UploadedFile;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** S3 없이 서비스를 확인하기 위한 저장소. 브라우저가 올리는 일은 {@link #put}으로 흉내 낸다. */
public class FakeFileStorage implements FileStorage {

    /** 올라왔지만 공개하지 않은 파일. */
    public final Map<String, byte[]> uploaded = new ConcurrentHashMap<>();
    /** 공개한 파일. */
    public final Map<String, byte[]> published = new ConcurrentHashMap<>();
    /** 공개하기 직전에 할 일. 다른 요청이 끼어드는 상황을 만들 때 쓴다. */
    public Runnable beforePublish = () -> { };

    public void put(String key, byte[] content) {
        uploaded.put(key, content);
    }

    @Override
    public UploadTicket issueUpload(String key, String contentType, long size) {
        return new UploadTicket("http://fake-upload/" + key, Map.of("content-type", contentType));
    }

    @Override
    public Optional<UploadedFile> findUploaded(String key) {
        return Optional.ofNullable(uploaded.get(key)).map(content -> new UploadedFile(content.length,
                Arrays.copyOf(content, Math.min(content.length, UploadedFile.HEAD_LENGTH))));
    }

    @Override
    public void publish(String key, String contentType) {
        beforePublish.run();
        published.put(key, uploaded.get(key));
    }

    @Override
    public void delete(String key) {
        published.remove(key);
    }

    @Override
    public String getUrl(String key) {
        return "http://fake/" + key;
    }
}
