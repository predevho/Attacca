package com.back.global.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * DB에 저장된 다음에만 할 일. 되돌려지면 하지 않는다.
 * 이미 저장됐으므로 이 일이 실패해도 요청은 성공으로 답한다. 실패해도 괜찮은 정리에만 쓴다.
 */
@Slf4j
public final class AfterCommit {

    private AfterCommit() {
    }

    public static void run(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    action.run();
                } catch (RuntimeException e) {
                    log.warn("저장한 뒤의 정리를 하지 못했습니다.", e);
                }
            }
        });
    }
}
