import { daysUntil, kstParts, kstTime, kstYear } from '@/lib/time/kst';

/** 이 날수까지는 "N일 남음", 넘으면 날짜로 보여준다. */
const COUNTDOWN_DAYS = 14;

export type DeadlineLabel = { text: string; urgent: boolean; ended: boolean };

const ENDED: DeadlineLabel = { text: '마감됨', urgent: false, ended: true };

/** 마감 표시. 이미 닫혔거나 마감 시각이 지났는지를 남은 날보다 먼저 본다. */
export function deadlineLabel(deadline: string | null, closed: boolean, now: Date): DeadlineLabel {
  if (closed) return ENDED;
  if (deadline === null) return { text: '상시 모집', urgent: false, ended: false };
  if (now.getTime() >= kstTime(deadline)) return ENDED;

  const { year, month, day, time } = kstParts(deadline);
  const days = daysUntil(deadline, now);
  if (days === 0) return { text: `오늘 ${time} 마감`, urgent: true, ended: false };
  if (days === 1) return { text: '내일 마감', urgent: true, ended: false };
  if (days <= COUNTDOWN_DAYS) return { text: `${days}일 남음`, urgent: false, ended: false };
  return { text: `${year === kstYear(now) ? '' : `${year}년 `}${month}월 ${day}일 마감`, urgent: false, ended: false };
}
