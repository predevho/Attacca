'use client';

import { useState } from 'react';
import { Button } from '@/components/ui/Button';
import { deleteBff, putBff } from '@/lib/api';
import { failureMessage } from '@/lib/failureMessage';
import type { FollowState } from '@/lib/follow/types';
import type { Load } from '@/lib/useLoad';

type FollowButtonProps = {
  memberId: number;
  nickname: string;
  account: number;
  /** 지금 팔로우하고 있는지. 차단하면 바뀌므로 부르는 쪽이 읽는다. */
  loaded: Load<FollowState>;
  /** 다른 계정으로 로그인했다. 앞 계정이 누른 것을 새 계정으로 다시 보내지 않고, 누구인지부터 다시 확인한다. */
  onAccountChanged: () => void;
};

/** 팔로우하고 취소하는 단추. 지금 상태를 모르면 팔로우하지 않은 것처럼 보이지 않는다. 상태를 읽은 뒤에만 누를 수 있다. */
export function FollowButton({ memberId, nickname, account, loaded, onAccountChanged }: FollowButtonProps) {
  const path = `/api/bff/members/${memberId}/follow`;
  // 이 화면에서 바꾼 뒤에는 바꾼 결과를 쓴다.
  const [changed, setChanged] = useState<boolean | null>(null);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const following = changed ?? loaded.data?.following;

  async function toggle() {
    if (sending || following === undefined) return;
    setSending(true);
    setError(null);
    const r = following ? await deleteBff(path, account) : await putBff(path, undefined, account);
    setSending(false);
    if (r.ok) setChanged(!following);
    else if (r.status === 409) onAccountChanged();
    else if (r.status === undefined || r.status >= 500 || r.status < 300) {
      // 처리된 뒤 응답만 잃었을 수 있다. 옛 상태를 맞는 것처럼 두지 않고 서버에 다시 묻는다.
      setChanged(null);
      loaded.retry();
      setError('응답을 받지 못해 지금 상태를 다시 확인했습니다.');
    } else setError(failureMessage(r, '반영하지 못했습니다. 다시 눌러 주세요.'));
  }

  if (following === undefined) {
    return loaded.status === 'failed'
      ? <Button type="button" variant="secondary" onClick={loaded.code === 409 ? onAccountChanged : loaded.retry} className="min-h-11 px-4">팔로우 여부 다시 확인</Button>
      : <Button type="button" variant="secondary" disabled className="min-h-11 min-w-24 px-4">확인 중</Button>;
  }
  return (
    <>
      <Button type="button" variant={following ? 'secondary' : 'primary'} disabled={sending} aria-busy={sending || undefined} onClick={() => void toggle()}
        aria-label={following ? `${nickname} 님 팔로잉, 누르면 취소` : `${nickname} 님 팔로우`} className="min-h-11 min-w-24 px-4">
        {following ? '팔로잉' : '팔로우'}
      </Button>
      {error && <p role="alert" className="order-last w-full text-sm text-danger">{error}</p>}
    </>
  );
}
