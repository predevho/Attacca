'use client';

import { useState } from 'react';
import { FollowButton } from '@/components/follow/FollowButton';
import { Button } from '@/components/ui/Button';
import { MoreMenu } from '@/components/ui/MoreMenu';
import { deleteBff, postBff, putBff } from '@/lib/api';
import { confirmBlock } from '@/lib/block/confirmBlock';
import type { BlockState } from '@/lib/block/types';
import { toCreateRoomRequest } from '@/lib/chat/logic';
import type { RoomDetail } from '@/lib/chat/types';
import { failureMessage } from '@/lib/failureMessage';
import type { FollowState } from '@/lib/follow/types';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import { useLoad } from '@/lib/useLoad';

type MemberActionsProps = {
  memberId: number;
  nickname: string;
  account: number;
  /** 다른 계정으로 로그인했다. 누구인지부터 다시 확인한다. */
  onAccountChanged: () => void;
};

/** 다른 회원의 프로필에서 할 수 있는 일. 내가 차단한 회원이면 팔로우 대신 차단 해제를 보인다. */
export function MemberActions({ memberId, nickname, account, onAccountChanged }: MemberActionsProps) {
  const blockPath = `/api/bff/members/${memberId}/block`;
  const block = useLoad<BlockState>(blockPath, '', account);
  const follow = useLoad<FollowState>(`/api/bff/members/${memberId}/follow`, '', account);
  const moveTo = useMoveFromHere();
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function change(blocked: boolean) {
    if (sending || (blocked && !confirmBlock(nickname))) return;
    setSending(true);
    setError(null);
    const r = blocked ? await putBff(blockPath, undefined, account) : await deleteBff(blockPath, account);
    setSending(false);
    if (r.status === 409) { onAccountChanged(); return; }
    if (!r.ok) setError(failureMessage(r, blocked ? '차단하지 못했습니다. 다시 시도해 주세요.' : '차단을 풀지 못했습니다. 다시 시도해 주세요.'));
    // 응답만 잃었을 수도 있고 차단하면 팔로우도 끊긴다. 늘 서버의 지금 상태를 다시 읽는다.
    block.retry();
    follow.retry();
  }

  /** 있던 방이면 그 방이, 없으면 새 방이 열린다. 첫 메시지를 보내기 전에는 상대에게 보이지 않는다. */
  async function openChat() {
    if (sending) return;
    setSending(true);
    setError(null);
    const r = await postBff<RoomDetail>('/api/bff/chat/rooms', toCreateRoomRequest([memberId], false, ''), account);
    if (r.ok && r.data) { moveTo(`/chat/${r.data.id}`); return; }
    setSending(false);
    if (r.status === 409) { onAccountChanged(); return; }
    setError(failureMessage(r, '대화를 열지 못했습니다. 다시 시도해 주세요.'));
  }

  const alert = error && <p role="alert" className="order-last w-full text-sm text-danger">{error}</p>;

  if (block.data === null) {
    return block.status === 'failed'
      ? <><Button type="button" variant="secondary" onClick={block.code === 409 ? onAccountChanged : block.retry} className="min-h-11 px-4">상태 다시 확인</Button>{alert}</>
      : <><Button type="button" variant="secondary" disabled className="min-h-11 min-w-24 px-4">확인 중</Button>{alert}</>;
  }
  if (block.data.blocked) {
    return (
      <>
        <p className="w-full text-sm text-ink-muted">차단한 회원입니다. 차단을 풀어도 끊긴 팔로우는 되살아나지 않습니다.</p>
        <Button type="button" variant="secondary" loading={sending} onClick={() => void change(false)} className="min-h-11 px-4">차단 해제</Button>
        {alert}
      </>
    );
  }
  return (
    <>
      <FollowButton memberId={memberId} nickname={nickname} account={account} loaded={follow} onAccountChanged={onAccountChanged} />
      <Button type="button" variant="secondary" disabled={sending} onClick={() => void openChat()} className="min-h-11 px-4">메시지</Button>
      <MoreMenu label={`${nickname} 님 메뉴`} disabled={sending} items={[{ label: '차단', onSelect: () => void change(true), danger: true }]} />
      {alert}
    </>
  );
}
