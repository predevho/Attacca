package com.back.domain.member.dto;

/**
 * 비회원에게 보여 주는 회원 표시정보.
 *
 * <p>{@code id}는 프로필을 비회원에게도 공개한 인증 연주자일 때만 넣고 나머지는 null이다. 화면은 id가 있을 때만
 * 프로필로 연결한다. {@link MemberDisplay}는 모든 회원의 id를 담으므로 공개 응답에 쓰지 않는다.
 *
 * <p>표시정보 자체를 노출할지는 도메인이 판단한다. 공연·게시글은 주최자/작성자가 콘텐츠의 일부라
 * 노출하고, 공지는 개인 명의가 아니라 운영 주체의 발언이므로 아예 담지 않는다.
 */
public record PublicMemberDisplay(Long id, String nickname, boolean verified) {
}
