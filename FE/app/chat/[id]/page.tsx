'use client';

import { useRef, useState } from 'react';
import { useParams } from 'next/navigation';
import { deleteBff, postBff, putBff, type BffResult } from '@/lib/api';
import { ChatRoomHeader } from '@/components/chat/ChatRoomHeader';
import { ChatRoomTimeline } from '@/components/chat/ChatRoomTimeline';
import { MemberSearchInput } from '@/components/chat/MemberSearchInput';
import { MessageComposer } from '@/components/chat/MessageComposer';
import { isGated, RoomGate } from '@/components/chat/RoomGate';
import { confirmBlock } from '@/lib/block/confirmBlock';
import { closeOutbox } from '@/lib/chat/outbox';
import { useReadReceipt } from '@/lib/chat/useReadReceipt';
import { useRoomMessages } from '@/lib/chat/useRoomMessages';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { failureMessage } from '@/lib/failureMessage';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import { useReloadFromHere } from '@/lib/navigation/useReloadFromHere';
import { PageContainer } from '@/components/layout/PageContainer';
import type { MemberHit, RoomDetail } from '@/lib/chat/types';

export default function ChatRoomPage() {
  const moveTo = useMoveFromHere();
  const reload = useReloadFromHere();
  const params = useParams<{ id: string }>();
  const roomId = Number(params.id);
  const { me, failed: identityFailed } = useRequireMe();
  const myId = me?.id ?? null;

  const scrollRef = useRef<HTMLDivElement | null>(null);
  const endRef = useRef<HTMLDivElement | null>(null);
  const {
    room, setRoom, refreshRoom, messages, outgoing, confirmedId, problem, offline,
    olderCursor, loadingOlder, loadOlder, send, retry, discard,
  } = useRoomMessages(roomId, myId, scrollRef);
  useReadReceipt(roomId, myId, confirmedId, endRef);

  const [inviting, setInviting] = useState(false);
  // 초대와 나가기는 한 번에 하나만 처리한다.
  const [busy, setBusy] = useState(false);
  const inviteRef = useRef<HTMLButtonElement | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  /** 방의 상태를 다시 읽지 못해 화면이 옛 것일 수 있다. */
  const [stale, setStale] = useState(false);
  // 방과 회원이 같을 때만 이어 쓴다.
  const draftKey = `${myId}:${roomId}`;
  const [draft, setDraft] = useState({ key: draftKey, text: '' });
  const [actionError, setActionError] = useState<string | null>(null);

  // 첫 메시지가 저장되면 요청이 될 수도, 바로 대화가 될 수도 있다. 어느 쪽인지 알 때까지 다음 것을 보내지 않는다.
  const sendingFirst = room?.phase === 'NEW' && (messages.length > 0 || outgoing.some((entry) => entry.state === 'sending'));

  async function invite(member: MemberHit) {
    if (busy) return;
    setBusy(true);
    setActionError(null);
    setNotice(null);
    const r = await postBff<RoomDetail>(`/api/bff/chat/rooms/${roomId}/participants`, { memberIds: [member.id] }, me?.id);
    setBusy(false);
    // BE가 갱신된 방을 돌려주므로 참여자 목록이 바로 반영된다. 이미 있는 사람이면 no-op(멱등).
    if (r.ok && r.data) {
      setRoom(r.data);
      const joined = r.data.participants.some((participant) => participant.id === member.id);
      setNotice(joined ? `${member.nickname} 님이 참여했습니다.` : `${member.nickname} 님에게 초대를 보냈습니다. 수락하면 참여합니다.`);
      setInviting(false);
      inviteRef.current?.focus();
    }
    else setActionError(r.message ?? '초대하지 못했습니다.');
  }

  /**
   * 요청에 답하거나 차단을 바꾼다. 성공하면 바뀐 것을 바로 보이고, 응답만 잃었을 수도 있어 성공과 실패 모두 방을 다시 읽는다.
   * 다시 읽지 못했으면 화면이 옛 상태일 수 있다고 알린다.
   */
  async function change(request: () => Promise<BffResult>, changed: Partial<RoomDetail>, fallback: string): Promise<boolean> {
    if (busy) return false;
    setBusy(true);
    setActionError(null);
    setStale(false);
    const r = await request();
    if (r.status === 409) { reload(); return false; } // 다른 계정으로 바뀌었다
    if (r.ok) setRoom((current) => current && { ...current, ...changed });
    setStale(!(await refreshRoom()));
    setBusy(false);
    if (!r.ok) setActionError(failureMessage(r, fallback));
    return r.ok;
  }

  const accept = () => change(() => postBff(`/api/bff/chat/rooms/${roomId}/accept`, undefined, me?.id), { phase: 'OPEN' }, '수락하지 못했습니다. 다시 시도해 주세요.');

  async function decline() {
    if (await change(() => postBff(`/api/bff/chat/rooms/${roomId}/decline`, undefined, me?.id), { phase: 'DECLINED' }, '거절하지 못했습니다. 다시 시도해 주세요.')) {
      moveTo('/chat', 'replace');
    }
  }

  function toggleBlock() {
    const other = room?.participants.find((participant) => participant.id !== myId);
    if (!room || !other) return;
    const path = `/api/bff/members/${other.id}/block`;
    if (room.blockedByMe) void change(() => deleteBff(path, me?.id), { blockedByMe: false }, '차단을 풀지 못했습니다. 다시 시도해 주세요.');
    else if (confirmBlock(other.nickname)) void change(() => putBff(path, undefined, me?.id), { blockedByMe: true }, '차단하지 못했습니다. 다시 시도해 주세요.');
  }

  async function leave() {
    // 되돌릴 수 없다(다시 들어오려면 누군가 초대해야 한다).
    if (!window.confirm('이 방에서 나갑니다. 다시 들어오려면 초대를 받아야 합니다.')) return;
    setBusy(true);
    setActionError(null);
    const r = await deleteBff(`/api/bff/chat/rooms/${roomId}/participants/me`, me?.id);
    if (r.ok) { closeOutbox(roomId); moveTo('/chat', 'replace'); return; }
    setBusy(false);
    setActionError(r.message ?? '나가지 못했습니다.');
  }

  if (problem === 'accountChanged') {
    return <PageContainer width="narrow" className="mt-16"><LoadFailed message="다른 계정으로 로그인했습니다. 화면을 새로고침해 주세요." /></PageContainer>;
  }
  if (problem === 'failed' || identityFailed) {
    return <PageContainer width="narrow" className="mt-16"><LoadFailed /></PageContainer>;
  }
  if (problem === 'missing') {
    return <PageContainer width="narrow" className="mt-16 text-sm text-ink-muted">없거나 접근할 수 없는 방입니다.</PageContainer>;
  }

  return (
    <PageContainer width="wide" className="flex h-[calc(100dvh-3.5rem)] min-h-0 flex-col px-3 pt-[max(0.75rem,env(safe-area-inset-top))] sm:px-4">
      <ChatRoomHeader
        room={room}
        me={me}
        busy={busy}
        inviteRef={inviteRef}
        onToggleInvite={() => { setActionError(null); setNotice(null); setInviting((value) => !value); }}
        onLeave={leave}
        onToggleBlock={toggleBlock}
      />

      {inviting && (
        <div className="mb-2 max-h-[50dvh] overflow-y-auto rounded-lg border border-line p-3">
          <MemberSearchInput disabled={busy} joinedIds={room?.participants.map((p) => p.id)} onPick={(member) => void invite(member)} />
        </div>
      )}

      <p role="status" className="text-sm text-ink-muted">{notice && <span className="mb-2 block">{notice}</span>}</p>
      {actionError && <p role="alert" className="mb-2 text-sm text-danger">{actionError}</p>}
      {stale && (
        <div role="alert" className="mb-2 flex items-center gap-2 text-sm text-danger">
          대화방의 상태를 확인하지 못했습니다.
          <button type="button" onClick={async () => setStale(!(await refreshRoom()))} className="min-h-11 px-2 font-semibold text-brand">다시 확인</button>
        </div>
      )}
      {offline && (
        <p role="status" className="mb-2 rounded bg-surface-muted px-3 py-1 text-xs text-warn">
          실시간 연결이 끊겨 다시 연결하고 있습니다. 새 메시지가 늦게 보일 수 있습니다.
        </p>
      )}

      <ChatRoomTimeline
        scrollRef={scrollRef}
        endRef={endRef}
        messages={messages}
        outgoing={outgoing}
        onRetry={retry}
        onDiscard={discard}
        viewerId={myId}
        olderCursor={olderCursor}
        loadingOlder={loadingOlder}
        onLoadOlder={loadOlder}
      />

      {room && isGated(room)
        ? <RoomGate room={room} busy={busy} onAccept={accept} onDecline={decline} onBlock={toggleBlock} onUnblock={toggleBlock} />
        : <MessageComposer value={draft.key === draftKey ? draft.text : ''} onChange={(text) => setDraft({ key: draftKey, text })} onSend={send} disabled={!room} waiting={sendingFirst} />}
    </PageContainer>
  );
}
