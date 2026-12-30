import type { Notification, NotificationType } from '@/lib/notification/types';

const HEADLINE: Record<NotificationType, string> = {
  RECRUITMENT_APPLIED: '공고에 새 지원이 왔습니다.',
  RECRUITMENT_ACCEPTED: '지원이 수락되었습니다.',
  RECRUITMENT_REJECTED: '지원이 거절되었습니다.',
  RECRUITMENT_CANCELED: '확정된 참여가 취소되었습니다.',
  VERIFICATION_APPROVED: '연주자 인증이 승인되었습니다.',
  VERIFICATION_REJECTED: '연주자 인증이 거절되었습니다.',
  VERIFICATION_REVOKED: '연주자 인증이 회수되었습니다.',
  NICKNAME_APPROVED: '닉네임 변경이 승인되었습니다.',
  NICKNAME_REJECTED: '닉네임 변경이 거절되었습니다.',
  PERFORMANCE_HIDDEN: '등록한 공연이 숨겨졌습니다.',
  PERFORMANCE_RESTORED: '숨겨졌던 공연이 다시 공개되었습니다.',
};

/** 이 화면을 연 뒤 서버에 새 종류가 생겼을 수 있어, 모르는 종류도 빈 줄로 두지 않는다. */
export function headlineOf({ type }: Notification): string {
  return HEADLINE[type] ?? '새 소식이 있습니다.';
}

/** 누르면 열 화면. */
export function hrefOf({ type, targetId }: Notification): string {
  switch (type) {
    case 'RECRUITMENT_APPLIED':
    case 'RECRUITMENT_CANCELED':
      return `/recruitments/${targetId}`;
    case 'RECRUITMENT_ACCEPTED':
    case 'RECRUITMENT_REJECTED':
      return '/recruitments/applications/me';
    case 'VERIFICATION_APPROVED':
    case 'VERIFICATION_REJECTED':
    case 'VERIFICATION_REVOKED':
      return '/verified-performer';
    case 'NICKNAME_APPROVED':
    case 'NICKNAME_REJECTED':
      return '/profile/account';
    case 'PERFORMANCE_HIDDEN':
    case 'PERFORMANCE_RESTORED':
      return `/performances/${targetId}`;
    default:
      return '/notifications';
  }
}
