import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import { RoomListItem } from '@/components/chat/RoomListItem';
import { lastMessageText, roomName, roomTime, unreadText } from '@/lib/chat/room';
import type { RoomSummary } from '@/lib/chat/types';
import { isRearranged } from '@/lib/chat/useRoomList';

const member = (id: number, nickname: string, verified = false) => ({ id, nickname, verified });
const direct: RoomSummary = {
  id: 1, type: 'DIRECT', displayName: '한지오', members: [member(2, '한지오', true)], participantCount: 2,
  lastMessage: { content: '토요일에 봬요', senderId: 2, senderNickname: '한지오', createdAt: '2026-12-29T14:05:00' },
  unreadCount: 3, lastMessageAt: '2026-12-29T14:05:00', phase: 'OPEN',
};
const group: RoomSummary = {
  ...direct, id: 5, type: 'GROUP', displayName: null, participantCount: 6,
  members: [member(2, '한지오'), member(3, '정이안'), member(4, '오보에'), member(5, '첼로')],
};
const now = new Date('2026-12-29T15:00:00+09:00');

describe('방 이름', () => {
  const others = ['가', '나', '다', '라'].map((nickname) => ({ nickname }));
  it.each([
    ['정한 이름이 먼저다', { type: 'GROUP', title: '앙상블', others, otherCount: 4 }, '앙상블'],
    ['1:1은 상대 이름', { type: 'DIRECT', title: null, others: [{ nickname: '가' }], otherCount: 1 }, '가'],
    ['상대가 없는 1:1', { type: 'DIRECT', title: null, others: [], otherCount: 0 }, '대화 상대 없음'],
    ['세 명까지는 모두 쓴다', { type: 'GROUP', title: null, others: others.slice(0, 3), otherCount: 3 }, '가, 나, 다'],
    ['넷부터 나머지를 센다', { type: 'GROUP', title: null, others, otherCount: 9 }, '가, 나, 다 외 6명'],
    ['혼자 남은 그룹', { type: 'GROUP', title: null, others: [], otherCount: 0 }, '나만 있는 방'],
  ] as const)('%s', (_name, room, expected) => {
    expect(roomName({ ...room, others: [...room.others] })).toBe(expected);
  });
});

describe('마지막 메시지', () => {
  it('내가 보낸 것은 1:1에서도 표시한다', () => expect(lastMessageText(direct, 2)).toBe('나: 토요일에 봬요'));
  it('1:1 상대가 보낸 것은 내용만 쓴다', () => expect(lastMessageText(direct, 9)).toBe('토요일에 봬요'));
  it('그룹은 보낸 사람을 붙인다', () => expect(lastMessageText(group, 9)).toBe('한지오: 토요일에 봬요'));
  it('긴 메시지는 앞부분만 쓴다', () => {
    const long = { ...direct, lastMessage: { ...direct.lastMessage!, content: '🎻'.repeat(2000) } };
    expect(lastMessageText(long, 9)).toBe(`${'🎻'.repeat(100)}…`);
  });
  it('아직 없으면 그렇게 알린다', () => expect(lastMessageText({ ...direct, lastMessage: null }, 9)).toMatch(/없습니다/));
});

describe('목록의 시각', () => {
  it.each([
    ['2026-12-29T00:00:00', '오전 12:00'],
    ['2026-12-29T14:05:00.123456', '오후 2:05'],
    ['2026-12-28T23:59:59', '어제'],
    ['2026-12-27T10:00:00', '12월 27일'],
    ['2025-12-31T10:00:00', '2025년 12월 31일'],
    ['2026-12-30T00:00:10', '오전 12:00'],
  ])('%s → %s', (value, expected) => expect(roomTime(value, now)).toBe(expected));

  it('기기 시간대와 상관없이 한국 날짜로 센다', () => {
    expect(roomTime('2026-12-28T23:59:00', new Date('2026-12-28T15:01:00Z'))).toBe('어제'); // 한국은 29일 0시 1분
  });
});

it('안 읽은 수는 99를 넘으면 줄인다', () => {
  expect([1, 99, 100].map(unreadText)).toEqual(['1', '99', '99+']);
});

describe('RoomListItem', () => {
  const show = (room: RoomSummary) => render(<ul><RoomListItem room={room} myId={9} now={now} /></ul>);

  it('줄 전체가 방으로 가는 링크이고, 이름에 안 읽은 수까지 들어간다', () => {
    show(direct);
    const link = screen.getByRole('link', { name: /한지오.*읽지 않은 메시지 3개.*오후 2:05.*토요일에 봬요/ });
    expect(link).toHaveAttribute('href', '/chat/1');
    expect(screen.getByRole('img', { name: '인증 연주자' })).toBeInTheDocument();
  });

  it('다 읽었으면 숫자가 없다', () => {
    show({ ...direct, unreadCount: 0 });
    expect(screen.getByRole('link')).not.toHaveTextContent('읽지 않은');
  });

  it('그룹은 만든 이름과 전체 인원을 보인다', () => {
    show(group);
    expect(screen.getByRole('link')).toHaveTextContent('한지오, 정이안, 오보에 외 2명');
    expect(screen.getByRole('link')).toHaveTextContent('참여자 6명');
  });

  it('메시지가 없으면 시각도 없다', () => {
    show({ ...direct, lastMessage: null });
    expect(screen.queryByRole('time')).not.toBeInTheDocument();
  });

  it.each([0, 1, 2, 3, 4])('참여자가 %i명이어도 그린다', (count) => {
    show({ ...group, members: group.members.slice(0, count) });
    expect(screen.getByRole('link')).toBeInTheDocument();
  });
});

describe('순서가 바뀌었는지', () => {
  const rooms = (...ids: number[]) => ids.map((id) => ({ ...direct, id }));
  it.each([
    ['그대로', [1, 2], false, [1, 2], null, false],
    ['뒤쪽까지 읽어 둔 목록의 첫 쪽이 그대로', [1, 2, 3], false, [1, 2], 'c', false],
    ['위로 올라온 방', [1, 2], false, [2, 1], null, true],
    ['새 방', [1, 2], false, [3, 1, 2], null, true],
    ['나간 방', [1, 2], false, [1], null, true],
    ['첫 쪽은 같은데 뒤에 방이 생김', [1, 2], false, [1, 2], 'c', true],
    ['첫 쪽은 같은데 뒤의 방이 없어짐', [1, 2], true, [1, 2], null, true],
    ['뒤에 더 있는 것까지 그대로', [1, 2], true, [1, 2], 'c', false],
  ] as const)('%s', (_name, shown, hasMore, first, nextCursor, expected) => {
    expect(isRearranged(rooms(...shown), hasMore, { items: rooms(...first), nextCursor })).toBe(expected);
  });
});
