/**
 * 비밀번호 변경, 모든 기기 로그아웃, 탈퇴가 함께 쓰는 잠금.
 * 겹치면 탈퇴로 지운 로그인 쿠키를 늦게 온 비밀번호 변경 응답이 되살릴 수 있다.
 */
export type AccountLock = { locked: boolean; setLocked: (locked: boolean) => void };
