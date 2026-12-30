package com.back.domain.verifiedperformer.entity;

import java.time.LocalDateTime;

/** 신청자가 증빙으로 낸 계정에 올려 자기 것임을 보이는 코드. */
public record OwnershipCode(String code, LocalDateTime expiresAt) {

    public boolean isExpiredAt(LocalDateTime now) {
        return !now.isBefore(expiresAt);
    }
}
