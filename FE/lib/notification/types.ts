export type NotificationType =
  | 'RECRUITMENT_APPLIED' | 'RECRUITMENT_ACCEPTED' | 'RECRUITMENT_REJECTED' | 'RECRUITMENT_CANCELED'
  | 'VERIFICATION_APPROVED' | 'VERIFICATION_REJECTED' | 'VERIFICATION_REVOKED'
  | 'NICKNAME_APPROVED' | 'NICKNAME_REJECTED'
  | 'PERFORMANCE_HIDDEN' | 'PERFORMANCE_RESTORED';

export type Notification = {
  id: number;
  type: NotificationType;
  /** 공고나 공연의 번호. */
  targetId: number | null;
  /** 그때의 공고 제목이나 신청한 닉네임. */
  subject: string | null;
  /** 상대나 관리자가 적은 사유. */
  detail: string | null;
  read: boolean;
  createdAt: string;
};

export type EmailTopic = 'RECRUITMENT_RESULT' | 'RECRUITMENT_CANCELLATION' | 'VERIFICATION' | 'NICKNAME' | 'MODERATION';
export type EmailSetting = { topic: EmailTopic; enabled: boolean };
