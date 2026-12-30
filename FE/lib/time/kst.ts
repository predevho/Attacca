/**
 * 서버의 LocalDateTime 글자("2026-12-29T15:00:00")를 한국 시각으로 다룬다. 브라우저 시간대를 쓰지 않는다.
 */
const DAY = 24 * 60 * 60 * 1000;
const KST_OFFSET = 9 * 60 * 60 * 1000;
const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토'];

/** 글자가 가리키는 순간. */
export function kstTime(value: string): number {
  const time = value.slice(0, 19);
  return Date.parse(`${time.length === 16 ? `${time}:00` : time}+09:00`);
}

function kstDay(time: number): number {
  return Math.floor((time + KST_OFFSET) / DAY);
}

/** 한국 달력으로 오늘부터 며칠 뒤인지. 지난 날이면 음수. */
export function daysUntil(value: string, now: Date): number {
  return kstDay(kstTime(value)) - kstDay(now.getTime());
}

export function kstYear(now: Date): number {
  return new Date(now.getTime() + KST_OFFSET).getUTCFullYear();
}

export function kstToday(now: Date): { year: number; month: number; day: number } {
  const date = new Date(now.getTime() + KST_OFFSET);
  return { year: date.getUTCFullYear(), month: date.getUTCMonth() + 1, day: date.getUTCDate() };
}

/** 예: "12월 29일 화요일" */
export function fullDate(now: Date): string {
  const { month, day } = kstToday(now);
  return `${month}월 ${day}일 ${WEEKDAYS[new Date(now.getTime() + KST_OFFSET).getUTCDay()]}요일`;
}

export type KstParts = { year: number; month: number; day: number; weekday: string; time: string };

export function kstParts(value: string): KstParts {
  const [year, month, day] = value.slice(0, 10).split('-').map(Number);
  return { year, month, day, weekday: WEEKDAYS[new Date(Date.UTC(year, month - 1, day)).getUTCDay()], time: value.slice(11, 16) };
}

/** 예: "2027년 1월 7일 (목) 23:59" */
export function fullDateTime(value: string): string {
  const { year, month, day, weekday, time } = kstParts(value);
  return `${year}년 ${month}월 ${day}일 (${weekday}) ${time}`;
}

/** datetime-local 입력값. 0초면 분까지만 쓰고, 초가 있으면 저장할 때 시각이 바뀌지 않게 그대로 둔다. */
export function toInputTime(value: string): string {
  const seconds = value.slice(17, 19);
  return seconds === '' || seconds === '00' ? value.slice(0, 16) : value.slice(0, 19);
}
