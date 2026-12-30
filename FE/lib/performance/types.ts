/**
 * 주최자 표시. 공개 조회에는 프로필을 공개한 인증 연주자만 회원 id가 있다(BE의 PublicMemberDisplay).
 * 그래서 id는 선택이고,
 * 수정·삭제 판정(canEdit)은 id가 없으면 자연히 false가 된다.
 */
export type OrganizerDisplay = { id?: number | null; hasProfile?: boolean; nickname: string; verified: boolean };

export type Cancellation = { reason: string; canceledAt: string };

/** 바뀌기 전의 공연 일정. changedAt은 다음 일정으로 바꾼 시각이다. */
export type PreviousSchedule = { performedAt: string; venue: string; changedAt: string };

export type Performance = {
  id: number;
  organizer: OrganizerDisplay;
  title: string;
  description: string | null;
  performedAt: string;
  venue: string;
  program: string | null;
  ticketInfo: string | null;
  ticketUrl: string | null;
  posterImageUrl: string | null;
  /** 취소하지 않았으면 null이다. */
  cancellation: Cancellation | null;
  /** 관리자가 숨긴 공연을 주최자와 관리자가 볼 때만 있다. */
  hiding?: { reason: string; hiddenAt: string } | null;
  /** 바뀌기 전의 일정. 최근에 바뀐 것부터다. */
  previousSchedules: PreviousSchedule[];
  createdAt: string;
  /** 공개 조회에는 없다. */
  updatedAt?: string;
};

/** 등록/수정 폼 값(모두 문자열, BE PerformanceRequest로 그대로 전송). */
export type PerformanceFormValues = {
  title: string;
  description: string;
  performedAt: string;
  venue: string;
  program: string;
  ticketInfo: string;
  ticketUrl: string;
};
