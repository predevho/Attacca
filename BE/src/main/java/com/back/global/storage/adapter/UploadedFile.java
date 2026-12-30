package com.back.global.storage.adapter;

/** 실제로 올라온 파일의 크기와 앞부분 {@value #HEAD_LENGTH}바이트. */
public record UploadedFile(long size, byte[] head) {

    public static final int HEAD_LENGTH = 12;
}
