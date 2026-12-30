import type { Author } from '@/lib/feed/types';

export type RoomType = 'DIRECT' | 'GROUP';

export type ParticipantView = { id: number; nickname: string; verified: boolean; online: boolean };

/**
 * 1:1에서 내가 지금 할 수 있는 일. NEW=메시지가 없음, WAITING=내 요청의 답을 기다림, REQUESTED=받은 요청,
 * DECLINED=내가 거절함, OPEN=자유롭게 대화. 그룹은 늘 OPEN이다. 상대가 거절한 것은 WAITING으로 온다.
 */
export type RoomPhase = 'NEW' | 'WAITING' | 'REQUESTED' | 'DECLINED' | 'OPEN';

/** senderNickname은 방을 나간 사람이어도 온다. */
export type LastMessage = { content: string; senderId: number; senderNickname: string | null; createdAt: string };

export type RoomSummary = {
  id: number;
  type: RoomType;
  /** 1:1은 상대 닉네임, 그룹은 정한 이름. 이름을 정하지 않은 그룹이면 null이다. */
  displayName: string | null;
  /** 나를 뺀 참여자 최대 4명. */
  members: Author[];
  /** 나를 포함한 전체 인원. */
  participantCount: number;
  lastMessage: LastMessage | null;
  unreadCount: number;
  lastMessageAt: string | null;
  phase: RoomPhase;
};

export type RoomDetail = {
  id: number;
  type: RoomType;
  title: string | null;
  /** 1:1은 상대가 나갔어도 늘 두 사람이다. */
  participants: ParticipantView[];
  createdAt: string;
  phase: RoomPhase;
  blockedByMe: boolean;
  /** 초대했지만 아직 참여하지 않은 회원. 거절한 회원도 똑같이 온다. */
  invited: Author[];
};

/** 받은 단체방 초대. members는 방에 있는 사람 최대 4명이다. */
export type ChatInvitation = {
  id: number;
  roomId: number;
  title: string | null;
  members: Author[];
  participantCount: number;
  inviter: Author;
  createdAt: string;
};

export type ChatMessage = {
  id: number;
  roomId: number;
  sender: { id: number; nickname: string; verified: boolean };
  content: string;
  createdAt: string;
  /** 보낸 기기가 붙인 번호. 이 규칙이 생기기 전의 메시지는 null. */
  clientMessageId: string | null;
};

/** 메시지 한 쪽. `nextCursor`는 같은 방향으로 더 있을 때만 온다. */
export type MessagePage = { items: ChatMessage[]; nextCursor: number | null };

/** 회원 검색 결과 한 건. BE MemberDisplay 와 1:1. */
export type MemberHit = Author;
