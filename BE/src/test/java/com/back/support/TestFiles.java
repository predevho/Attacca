package com.back.support;

import com.back.global.storage.metadata.FileMetadata;

/** 실제로 올리지 않고 파일 행만 만든다. */
public final class TestFiles {

    private TestFiles() {
    }

    /** 올리기를 마쳐 글이나 프로필에 붙일 수 있는 파일. */
    public static FileMetadata temporary(String key, String name, String contentType, long size, Long uploaderId) {
        FileMetadata file = FileMetadata.createUploading(key, name, contentType, size, uploaderId);
        file.completeUpload();
        return file;
    }

    public static FileMetadata temporaryPng(String key, Long uploaderId) {
        return temporary(key, "photo.png", "image/png", 10L, uploaderId);
    }

    public static FileMetadata attached(String key, String name, String contentType, long size, Long uploaderId) {
        FileMetadata file = temporary(key, name, contentType, size, uploaderId);
        file.attach();
        return file;
    }
}
