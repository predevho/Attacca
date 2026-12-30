'use client';

import { useRef, useState } from 'react';
import { MemberSearchInput } from '@/components/chat/MemberSearchInput';
import { StartBar } from '@/components/chat/StartBar';
import { PageContainer } from '@/components/layout/PageContainer';
import { BackLink } from '@/components/ui/BackLink';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { loginHref } from '@/lib/auth/loginHref';
import { postBff } from '@/lib/api';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import { toCreateRoomRequest } from '@/lib/chat/logic';
import type { MemberHit, RoomDetail } from '@/lib/chat/types';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';

/** 사람을 찾아 고르고 대화를 시작한다. 한 명이면 1:1, 두 명부터 그룹이다. 한 명과도 그룹을 만들 수 있다. */
function NewChat({ account, onEmptied }: { account: number; onEmptied: () => void }) {
  const moveTo = useMoveFromHere();
  const [picked, setPicked] = useState<MemberHit[]>([]);
  // 그룹이 된 뒤에는 사람을 빼도 그대로 둔다. 적던 이름이 사라지지 않고, 1:1로는 단추로 돌아간다.
  const [asGroup, setAsGroup] = useState(false);
  const [title, setTitle] = useState('');
  const [starting, setStarting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [maybeCreated, setMaybeCreated] = useState(false);

  function clearError() { setError(null); setMaybeCreated(false); }

  function change(next: MemberHit[]) {
    setPicked(next);
    clearError();
    if (next.length === 0) { setAsGroup(false); setTitle(''); }
    else if (next.length > 1) setAsGroup(true);
  }
  const without = (id: number) => picked.filter((member) => member.id !== id);

  async function start() {
    if (starting) return;
    setStarting(true);
    clearError();
    const r = await postBff<RoomDetail>('/api/bff/chat/rooms', toCreateRoomRequest(picked.map((member) => member.id), asGroup, title), account);
    if (r.ok && r.data) { moveTo(`/chat/${r.data.id}`, 'replace'); return; }
    if (r.status === 401) { moveTo(loginHref()); return; }
    setStarting(false);
    // 1:1은 다시 눌러도 같은 방이 열린다. 그룹은 응답만 못 받았을 수 있어 두 번 만들지 않게 알린다.
    const unsure = asGroup && (r.status === undefined || r.status >= 500 || r.status < 300);
    setMaybeCreated(unsure);
    setError(unsure ? '그룹이 만들어졌는지 확인하지 못했습니다. 채팅 목록을 먼저 확인해 주세요.' : r.message ?? '대화를 시작하지 못했습니다.');
  }

  return (
    <>
      <div className="mt-4 flex-1">
        <MemberSearchInput disabled={starting} pickedIds={picked.map((member) => member.id)}
          onPick={(member) => change(picked.some((p) => p.id === member.id) ? without(member.id) : [...picked, member])} />
      </div>
      {picked.length > 0 && (
        <StartBar picked={picked} asGroup={asGroup} title={title} starting={starting} error={error} maybeCreated={maybeCreated}
          onRemove={(id) => change(without(id))} onTitle={setTitle} onAsGroup={(group) => { setAsGroup(group); clearError(); }} onStart={start} onEmptied={onEmptied} />
      )}
    </>
  );
}

export default function ChatNewPage() {
  const { me, failed: identityFailed } = useRequireMe();
  const headingRef = useRef<HTMLHeadingElement | null>(null);

  return (
    <PageContainer width="narrow" className="flex min-h-[calc(100dvh-7.5rem)] flex-col pt-2 md:min-h-[calc(100dvh-3.5rem)] md:pt-6">
      <div><BackLink href="/chat">채팅</BackLink></div>
      <h1 ref={headingRef} tabIndex={-1} className="mt-1 text-2xl font-bold tracking-tight outline-none">새 대화</h1>
      {identityFailed ? <div className="mt-4"><LoadFailed /></div>
        : me ? <NewChat account={me.id} onEmptied={() => headingRef.current?.focus()} />
          : <p role="status" className="py-10 text-center text-sm text-ink-faint">불러오는 중…</p>}
    </PageContainer>
  );
}
