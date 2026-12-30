package com.back.domain.block.service;

/**
 * 차단하면 함께 끊어야 할 것을 가진 도메인이 구현한다. 차단하는 트랜잭션 안에서, 두 회원을 잠근 뒤에 부른다.
 *
 * <p>구현은 {@link BlockQueryService}만 쓸 수 있다. {@link BlockService}를 쓰면 서로를 기다려 서버가 뜨지 않는다.
 */
public interface BlockListener {

    void onBlocked(Long blockerId, Long blockedId);
}
