package com.back.global.storage.upload;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/** 올릴 수 있는 파일 형식. SVG는 안에 스크립트를 담을 수 있어 받지 않는다. */
public enum FileType {
    JPEG("image/jpeg", Set.of("jpg", "jpeg", "jfif"), new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}),
    PNG("image/png", Set.of("png"), new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A}),
    WEBP("image/webp", Set.of("webp"), new byte[] {'R', 'I', 'F', 'F'}),
    PDF("application/pdf", Set.of("pdf"), new byte[] {'%', 'P', 'D', 'F', '-'});

    /** WebP는 "RIFF" 뒤에 파일 크기 4바이트가 오고 그다음에 형식 이름이 온다. */
    private static final byte[] WEBP_NAME = {'W', 'E', 'B', 'P'};
    private static final int WEBP_NAME_AT = 8;

    private final String contentType;
    private final Set<String> extensions;
    private final byte[] signature;

    FileType(String contentType, Set<String> extensions, byte[] signature) {
        this.contentType = contentType;
        this.extensions = extensions;
        this.signature = signature;
    }

    /** 형식과 확장자가 서로 맞을 때만 찾는다. */
    static Optional<FileType> of(String contentType, String fileName) {
        String name = fileName.toLowerCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(type -> type.contentType.equalsIgnoreCase(contentType)
                        && type.extensions.stream().anyMatch(extension -> name.endsWith("." + extension)))
                .findFirst();
    }

    static FileType ofStored(String contentType) {
        return Arrays.stream(values()).filter(type -> type.contentType.equals(contentType)).findFirst()
                .orElseThrow(() -> new IllegalStateException("모르는 파일 형식입니다: " + contentType));
    }

    /** 파일 앞부분이 이 형식으로 시작하는지 본다. 이름만 바꾼 다른 파일을 걸러낸다. */
    boolean matches(byte[] head) {
        return startsWith(head, 0, signature) && (this != WEBP || startsWith(head, WEBP_NAME_AT, WEBP_NAME));
    }

    String contentType() {
        return contentType;
    }

    /** 저장할 때 붙이는 확장자. 사용자가 보낸 값을 주소에 쓰지 않는다. */
    String extension() {
        return this == JPEG ? "jpg" : name().toLowerCase(Locale.ROOT);
    }

    private static boolean startsWith(byte[] value, int from, byte[] expected) {
        return value.length >= from + expected.length
                && Arrays.equals(value, from, from + expected.length, expected, 0, expected.length);
    }
}
