import { useState, type ComponentProps } from 'react';
import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
vi.mock('next/navigation', () => ({ useRouter: () => ({ back: vi.fn() }) }));

import { MessageBubble } from '@/components/chat/MessageBubble';
import { MessageComposer } from '@/components/chat/MessageComposer';
import { ChatRoomHeader } from '@/components/chat/ChatRoomHeader';
import { ChatRoomTimeline } from '@/components/chat/ChatRoomTimeline';
import type { RoomDetail, ChatMessage } from '@/lib/chat/types';

describe('MessageBubble', () => {
  const m: ChatMessage = { id: 1, roomId: 1, sender: { id: 2, nickname: '홍길동', verified: false }, content: '안녕', createdAt: '2026-08-01T09:05:00', clientMessageId: null };
  it('상대 메시지는 발신자 이름 표시', () => {
    render(<MessageBubble message={m} mine={false} />);
    expect(screen.getByText('홍길동')).toBeInTheDocument();
    expect(screen.getByText('안녕')).toBeInTheDocument();
  });
  it('내 메시지는 발신자 이름 생략', () => {
    render(<MessageBubble message={m} mine={true} />);
    expect(screen.queryByText('홍길동')).not.toBeInTheDocument();
    expect(screen.getByText('안녕')).toBeInTheDocument();
  });
  it('긴 메시지는 단어 단위가 없어도 버블 안에서 줄바꿈', () => {
    render(<MessageBubble message={{ ...m, content: 'a'.repeat(200) }} mine />);
    expect(screen.getByText('a'.repeat(200))).toHaveClass('break-all');
  });
});

/** 쓰던 내용은 화면이 들고 있다. */
function Composer(props: Omit<ComponentProps<typeof MessageComposer>, 'value' | 'onChange'>) {
  const [value, setValue] = useState('');
  return <MessageComposer {...props} value={value} onChange={setValue} />;
}

describe('MessageComposer', () => {
  it('빈 값은 전송 안 함', () => {
    const onSend = vi.fn();
    render(<Composer onSend={onSend} />);
    fireEvent.click(screen.getByRole('button', { name: '전송' }));
    expect(onSend).not.toHaveBeenCalled();
  });
  it('입력 후 전송 시 onSend(content) + 입력 비움', () => {
    const onSend = vi.fn();
    render(<Composer onSend={onSend} />);
    const input = screen.getByLabelText('메시지 입력') as HTMLTextAreaElement;
    fireEvent.change(input, { target: { value: '안녕' } });
    fireEvent.click(screen.getByRole('button', { name: '전송' }));
    expect(onSend).toHaveBeenCalledWith('안녕');
    expect(input.value).toBe('');
  });
  it('Enter 키로 전송', () => {
    const onSend = vi.fn();
    render(<Composer onSend={onSend} />);
    const input = screen.getByLabelText('메시지 입력');
    fireEvent.change(input, { target: { value: '안녕' } });
    fireEvent.keyDown(input, { key: 'Enter' });
    expect(onSend).toHaveBeenCalledWith('안녕');
  });
  it('한글 조합 중 Enter는 전송하지 않는다', () => {
    const onSend = vi.fn();
    render(<Composer onSend={onSend} />);
    const input = screen.getByLabelText('메시지 입력');
    fireEvent.change(input, { target: { value: '중복' } });

    fireEvent.keyDown(input, { key: 'Enter', isComposing: true });

    expect(onSend).not.toHaveBeenCalled();
  });
  it('disabled면 전송 버튼 비활성 + onSend 미호출', () => {
    const onSend = vi.fn();
    render(<Composer onSend={onSend} disabled />);
    expect(screen.getByRole('button', { name: '전송' })).toBeDisabled();
    fireEvent.click(screen.getByRole('button', { name: '전송' }));
    expect(onSend).not.toHaveBeenCalled();
  });
  it('모바일 하단 safe-area를 확보', () => {
    render(<Composer onSend={() => {}} />);
    expect(screen.getByRole('contentinfo')).toHaveClass('pb-[env(safe-area-inset-bottom)]');
  });
});

const directRoom: RoomDetail = {
  id: 1,
  type: 'DIRECT',
  title: null,
  participants: [
    { id: 2, nickname: '홍길동', verified: false, online: true },
    { id: 9, nickname: '나', verified: false, online: true },
  ],
  createdAt: '',
  phase: 'OPEN',
  blockedByMe: false,
  invited: [],
};

describe('ChatRoomHeader', () => {
  it('DIRECT 방에서는 내 이름을 제외한 상대 이름만 표시한다', () => {
    render(<ChatRoomHeader room={directRoom} me={{ id: 9, nickname: '나', role: 'USER', verified: false }} onToggleInvite={() => {}} onLeave={() => {}} />);
    expect(screen.getByRole('heading')).toHaveTextContent('홍길동');
    expect(screen.getByRole('heading')).not.toHaveTextContent('나');
    expect(screen.queryByRole('button', { name: '초대' })).not.toBeInTheDocument();
  });

  it('이름 없는 그룹은 목록과 같은 규칙으로 이름을 만든다', () => {
    const participants = ['나', '가', '나래', '다솜', '라온'].map((nickname, i) => ({ id: 9 + i, nickname, verified: false, online: false }));
    render(<ChatRoomHeader room={{ ...directRoom, type: 'GROUP', participants }} me={{ id: 9, nickname: '나', role: 'USER', verified: false }} onToggleInvite={() => {}} onLeave={() => {}} />);
    expect(screen.getByRole('heading')).toHaveTextContent('가, 나래, 다솜 외 1명');
  });

  it.each([[6, true], [7, false]])('참여자가 %i명이면 펼쳐 둔 상태가 %s다', (count, open) => {
    const participants = Array.from({ length: count }, (_, i) => ({ id: 9 + i, nickname: `단원${i}`, verified: false, online: false }));
    render(<ChatRoomHeader room={{ ...directRoom, type: 'GROUP', participants }} me={{ id: 9, nickname: '나', role: 'USER', verified: false }} onToggleInvite={() => {}} onLeave={() => {}} />);
    expect(screen.getByRole('group', { name: '참여자' }).hasAttribute('open')).toBe(open);
    expect(screen.getByText(`참여자 ${count}명`)).toBeInTheDocument();
  });

  it('초대했지만 참여하지 않은 사람을 따로 보인다', () => {
    render(<ChatRoomHeader room={{ ...directRoom, type: 'GROUP', invited: [{ id: 5, nickname: '오보에', verified: false }] }} me={{ id: 9, nickname: '나', role: 'USER', verified: false }} onToggleInvite={() => {}} onLeave={() => {}} />);
    expect(screen.getByText('참여자 2명 · 수락 대기 1명')).toBeInTheDocument();
    expect(screen.getByText('오보에 · 수락 대기')).toBeInTheDocument();
  });

  it('내가 누구인지 아직 모르면 이름을 비워 둔다', () => {
    render(<ChatRoomHeader room={directRoom} me={null} onToggleInvite={() => {}} onLeave={() => {}} />);
    expect(screen.getByRole('heading')).toBeEmptyDOMElement();
  });

  it('GROUP 방에서는 참여자와 초대·나가기 조작을 표시한다', () => {
    const onToggleInvite = vi.fn();
    const onLeave = vi.fn();
    render(<ChatRoomHeader room={{ ...directRoom, type: 'GROUP', title: '합주' }} me={{ id: 9, nickname: '나', role: 'USER', verified: false }} onToggleInvite={onToggleInvite} onLeave={onLeave} />);
    fireEvent.click(screen.getByRole('button', { name: '초대' }));
    fireEvent.click(screen.getByRole('button', { name: '나가기' }));
    expect(screen.getByRole('group', { name: '참여자' })).toHaveTextContent('나 (나)');
    expect(onToggleInvite).toHaveBeenCalledOnce();
    expect(onLeave).toHaveBeenCalledOnce();
  });
});

describe('ChatRoomTimeline', () => {
  it('이전 이력 버튼과 메시지 목록을 렌더링한다', () => {
    const onLoadOlder = vi.fn();
    render(<ChatRoomTimeline scrollRef={{ current: null }} endRef={{ current: null }} messages={[{ id: 1, roomId: 1, sender: { id: 2, nickname: '홍길동', verified: false }, content: '안녕', createdAt: '2026-08-01T09:00:00', clientMessageId: null }]} outgoing={[]} onRetry={() => {}} onDiscard={() => {}} viewerId={9} olderCursor={1} loadingOlder={false} onLoadOlder={onLoadOlder} />);
    fireEvent.click(screen.getByRole('button', { name: '이전 메시지 더 보기' }));
    expect(onLoadOlder).toHaveBeenCalledOnce();
    expect(screen.getByText('안녕')).toBeInTheDocument();
  });

  it('날짜별 구분선을 한 번씩 접근 가능하게 표시한다', () => {
    render(
      <ChatRoomTimeline
        scrollRef={{ current: null }} endRef={{ current: null }}
        messages={[
          { id: 1, roomId: 1, sender: { id: 2, nickname: '홍길동', verified: false }, content: '첫날', createdAt: '2026-08-01T09:00:00', clientMessageId: null },
          { id: 2, roomId: 1, sender: { id: 2, nickname: '홍길동', verified: false }, content: '같은 날', createdAt: '2026-08-01T18:00:00', clientMessageId: null },
          { id: 3, roomId: 1, sender: { id: 2, nickname: '홍길동', verified: false }, content: '다음 날', createdAt: '2026-08-02T09:00:00', clientMessageId: null },
        ]}
        outgoing={[]}
        onRetry={() => {}}
        onDiscard={() => {}}
        viewerId={9}
        olderCursor={null}
        loadingOlder={false}
        onLoadOlder={() => {}}
      />,
    );

    expect(screen.getAllByRole('separator')).toHaveLength(2);
    expect(screen.getByRole('separator', { name: '2026년 8월 1일 토요일 메시지' })).toBeInTheDocument();
    expect(screen.getByRole('separator', { name: '2026년 8월 2일 일요일 메시지' })).toBeInTheDocument();
  });
});
