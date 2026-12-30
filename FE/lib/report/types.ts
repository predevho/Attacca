import type { Author } from '@/lib/feed/types';

export type ReportTargetType = 'PERFORMANCE';
export type ReportReason = 'FAKE' | 'WRONG_INFO' | 'INAPPROPRIATE' | 'SPAM' | 'OTHER';
export type ReportCaseState = 'VISIBLE' | 'HIDDEN' | 'DELETED';
export type DecisionAction = 'HIDE' | 'RESTORE' | 'DISMISS';

/** 관리자 목록의 한 줄. at은 처리할 목록에서는 첫 신고, 숨긴 목록에서는 숨긴 시각이다. */
export type ReportCaseSummary = {
  targetType: ReportTargetType;
  targetId: number;
  title: string;
  state: ReportCaseState;
  openCount: number;
  at: string;
};

export type ReportItem = {
  id: number;
  reporter: Author;
  reason: ReportReason;
  /** 신고한 회원이 탈퇴했으면 지워져 null이다. */
  description: string | null;
  /** 신고한 뒤 내용이 바뀌었는지. */
  changedSince: boolean;
  createdAt: string;
};

export type ReportDecision = { id: number; action: DecisionAction; reason: string; decidedBy: Author; createdAt: string };

export type ReportCase = {
  targetType: ReportTargetType;
  targetId: number;
  title: string;
  owner: Author;
  state: ReportCaseState;
  contentVersion: number;
  openCount: number;
  /** 처리하지 않은 신고. 먼저 온 것부터 최대 100건이다. */
  reports: ReportItem[];
  /** 최근 것부터다. */
  decisions: ReportDecision[];
};

export const REASONS: { value: ReportReason; label: string }[] = [
  { value: 'FAKE', label: '실제로 열리지 않는 공연' },
  { value: 'WRONG_INFO', label: '일시나 장소 등이 사실과 다름' },
  { value: 'INAPPROPRIATE', label: '부적절한 내용' },
  { value: 'SPAM', label: '광고나 도배' },
  { value: 'OTHER', label: '기타' },
];

export const STATE_LABEL: Record<ReportCaseState, string> = { VISIBLE: '공개 중', HIDDEN: '숨김', DELETED: '작성자가 삭제함' };
export const ACTION_LABEL: Record<DecisionAction, string> = { HIDE: '숨김', RESTORE: '다시 공개', DISMISS: '문제없음' };
