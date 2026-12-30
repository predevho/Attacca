import { formatChatTime } from '@/lib/chat/logic';
import type { RoomSummary, RoomType } from '@/lib/chat/types';
import { daysUntil, kstParts, kstYear } from '@/lib/time/kst';

const MAX_NAMES = 3;

type Named = {
  type: RoomType;
  title: string | null;
  /** 나를 뺀 참여자. 전부가 아니라 앞의 몇 명이어도 된다. */
  others: { nickname: string }[];
  /** 나를 뺀 전체 인원. */
  otherCount: number;
};

/** 방 이름. 이름을 정하지 않은 그룹은 참여자 이름으로 만든다. 목록과 대화창이 같이 쓴다. */
export function roomName({ type, title, others, otherCount }: Named): string {
  if (title) return title;
  if (type === 'DIRECT') return others[0]?.nickname ?? '대화 상대 없음';
  if (otherCount === 0) return '나만 있는 방';
  const names = others.slice(0, MAX_NAMES);
  const rest = otherCount - names.length;
  return names.map((member) => member.nickname).join(', ') + (rest > 0 ? ` 외 ${rest}명` : '');
}

export function summaryName(room: RoomSummary): string {
  return roomName({ type: room.type, title: room.displayName, others: room.members, otherCount: room.participantCount - 1 });
}

/** 한 줄에 보일 만큼만. 긴 메시지를 다 넣으면 화면 읽기 프로그램이 전부 읽는다. */
const PREVIEW_LENGTH = 100;

/** 목록에 보일 마지막 메시지. 누가 보냈는지 헷갈릴 수 있는 경우에만 이름을 붙인다. */
export function lastMessageText({ type, lastMessage }: RoomSummary, myId: number): string {
  if (!lastMessage) return '아직 주고받은 메시지가 없습니다';
  const letters = [...lastMessage.content];
  const content = letters.length > PREVIEW_LENGTH ? `${letters.slice(0, PREVIEW_LENGTH).join('')}…` : lastMessage.content;
  if (lastMessage.senderId === myId) return `나: ${content}`;
  return type === 'GROUP' && lastMessage.senderNickname ? `${lastMessage.senderNickname}: ${content}` : content;
}

/** 오늘은 시각, 어제는 "어제", 그 전은 날짜. 한국 달력으로 센다. */
export function roomTime(value: string, now: Date): string {
  const days = daysUntil(value, now);
  if (days >= 0) return formatChatTime(value); // 기기 시계가 느려 내일로 계산돼도 시각으로 쓴다
  if (days === -1) return '어제';
  const { year, month, day } = kstParts(value);
  return `${year === kstYear(now) ? '' : `${year}년 `}${month}월 ${day}일`;
}

export function unreadText(count: number): string {
  return count > 99 ? '99+' : String(count);
}
