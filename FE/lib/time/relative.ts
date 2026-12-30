import { daysUntil, kstParts, kstTime, kstYear } from '@/lib/time/kst';

const MINUTE = 60_000;

/**
 * 글과 댓글의 시각. 짧게 쓰고, 정확한 시각은 <time>의 title로 준다.
 * 한 시간이 안 됐으면 자정을 넘겼더라도 분으로 쓴다. 그 뒤로는 한국 달력의 날짜로 센다.
 * `ago`는 뒤에 "전"을 붙여 읽을 수 있는 표현인지다.
 */
export function relativeTime(value: string, now: Date): { text: string; ago: boolean } {
  const minutes = Math.floor((now.getTime() - kstTime(value)) / MINUTE);
  if (minutes < 1) return { text: '방금', ago: false }; // 기기 시계가 조금 느려도 미래로 쓰지 않는다
  if (minutes < 60) return { text: `${minutes}분`, ago: true };

  const days = -daysUntil(value, now);
  if (days === 0) return { text: `${Math.floor(minutes / 60)}시간`, ago: true };
  if (days === 1) return { text: '어제', ago: false };
  if (days < 7) return { text: `${days}일`, ago: true };

  const { year, month, day } = kstParts(value);
  return { text: `${year === kstYear(now) ? '' : `${year}년 `}${month}월 ${day}일`, ago: false };
}
