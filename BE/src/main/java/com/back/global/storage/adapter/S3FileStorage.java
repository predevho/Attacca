package com.back.global.storage.adapter;

import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.storage.config.StorageProperties;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.MetadataDirective;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;

/**
 * S3 저장소. {@code incoming/} 아래로 올라온 파일을 확인한 뒤 원래 key로 복사한다.
 *
 * <p>공개하는 것은 {@code files/} 아래뿐이고, {@code incoming/}은 버킷의 수명 주기 규칙이 지운다.
 * 바로 지우면 아직 살아 있는 주소로 같은 자리에 다른 파일을 또 올릴 수 있다.
 */
@Component
public class S3FileStorage implements FileStorage {

    private static final String INCOMING = "incoming/";
    static final Duration UPLOAD_EXPIRY = Duration.ofMinutes(10);
    /** 지운 파일이 브라우저와 CDN에 남아 있는 시간이기도 하다. */
    private static final String CACHE_CONTROL = "public, max-age=3600";

    private final S3Client s3;
    private final S3Presigner presigner;
    private final String bucket;
    private final String publicBaseUrl;

    public S3FileStorage(S3Client s3, S3Presigner presigner, StorageProperties properties) {
        this.s3 = s3;
        this.presigner = presigner;
        this.bucket = properties.bucket();
        this.publicBaseUrl = properties.publicBaseUrl();
    }

    /**
     * 형식과 크기를 서명에 넣어 다르게 올리면 S3가 거절한다. {@code If-None-Match}도 서명해 두 번 쓸 수 없으므로,
     * 확인한 뒤에 내용이 바뀌지 않는다.
     */
    @Override
    public UploadTicket issueUpload(String key, String contentType, long size) {
        return call(() -> {
            PresignedPutObjectRequest signed = presigner.presignPutObject(presign -> presign
                    .signatureDuration(UPLOAD_EXPIRY)
                    .putObjectRequest(put -> put.bucket(bucket).key(INCOMING + key)
                            .contentType(contentType).contentLength(size).ifNoneMatch("*")));
            // Host와 Content-Length는 브라우저가 스스로 붙이고, 스크립트가 정할 수 없다.
            Map<String, String> headers = signed.signedHeaders().entrySet().stream()
                    .filter(header -> !header.getKey().equalsIgnoreCase("host")
                            && !header.getKey().equalsIgnoreCase("content-length"))
                    .collect(Collectors.toMap(Map.Entry::getKey, header -> header.getValue().getFirst()));
            return new UploadTicket(signed.url().toString(), headers);
        });
    }

    @Override
    public Optional<UploadedFile> findUploaded(String key) {
        return call(() -> {
            try {
                ResponseBytes<GetObjectResponse> head = s3.getObjectAsBytes(get -> get.bucket(bucket)
                        .key(INCOMING + key).range("bytes=0-" + (UploadedFile.HEAD_LENGTH - 1)));
                return Optional.of(new UploadedFile(totalSize(head.response()), head.asByteArray()));
            } catch (NoSuchKeyException e) {
                return Optional.empty();
            }
        });
    }

    /** 일부만 받을 때 전체 크기는 {@code Content-Range: bytes 0-11/2048}의 끝에 온다. */
    private static long totalSize(GetObjectResponse response) {
        String range = response.contentRange();
        return range == null ? response.contentLength()
                : Long.parseLong(range.substring(range.lastIndexOf('/') + 1));
    }

    @Override
    public void publish(String key, String contentType) {
        call(() -> s3.copyObject(copy -> copy
                .sourceBucket(bucket).sourceKey(INCOMING + key)
                .destinationBucket(bucket).destinationKey(key)
                .metadataDirective(MetadataDirective.REPLACE)
                .contentType(contentType).cacheControl(CACHE_CONTROL)));
    }

    @Override
    public void delete(String key) {
        call(() -> s3.deleteObject(delete -> delete.bucket(bucket).key(key)));
    }

    @Override
    public String getUrl(String key) {
        return publicBaseUrl + "/" + key;
    }

    private static <T> T call(Supplier<T> request) {
        try {
            return request.get();
        } catch (SdkException e) {
            throw new BusinessException(ErrorCode.FILE_UPLOAD_FAILED, e);
        }
    }
}
