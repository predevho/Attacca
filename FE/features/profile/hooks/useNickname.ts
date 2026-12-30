import { useCallback, useEffect, useState } from 'react';
import { cancelNicknameChange, changeNickname, readNicknameChange, requestNicknameChange } from '@/features/profile/api/profileApi';
import { getBff, type BffResult } from '@/lib/api';
import { validateNickname } from '@/lib/auth/signupValidation';
import { failureMessage } from '@/lib/failureMessage';
import type { Me } from '@/lib/feed/types';
import type { NicknameChange } from '@/lib/verification/nicknameChange';

type Message = { text: string; failed: boolean };
const CHANGED: Message = { text: '닉네임을 바꿨습니다.', failed: false };
const CANCELED: Message = { text: '변경 신청을 취소했습니다.', failed: false };

/** 일반 회원은 바로 바꾸고, 인증 연주자는 변경을 신청해 관리자의 승인을 기다린다. */
export function useNickname(initial: Me) {
  const [me, setMe] = useState(initial);
  const [draft, setDraft] = useState(initial.nickname);
  /** undefined는 아직 모름. 심사 중인데 새 신청서를 열지 않도록 신청한 적 없음(null)과 구분한다. */
  const [request, setRequest] = useState<NicknameChange | null | undefined>(initial.verified ? undefined : null);
  const [loadFailed, setLoadFailed] = useState(false);
  const [pending, setPending] = useState(false);
  const [invalid, setInvalid] = useState<string | undefined>();
  const [message, setMessage] = useState<Message | null>(null);

  /**
   * 이름과 신청을 함께 다시 읽는다. 하나만 새것이면 옛 이름과 새 신청이 섞여 보인다.
   * 화면의 회원 번호를 보내므로 다른 탭에서 계정을 바꿨으면 읽지 못한 것이 된다.
   */
  const refresh = useCallback(async () => {
    const [identity, latest] = await Promise.all([
      getBff<Me>('/api/bff/me/identity', initial.id), readNicknameChange(initial.id),
    ]);
    const read = identity.ok && identity.data && latest.ok
      ? { me: identity.data, request: latest.data ?? null } : null;
    setLoadFailed(!read);
    if (read) { setMe(read.me); setRequest(read.request); }
    return read;
  }, [initial.id]);

  // 응답을 받은 뒤에만 상태를 바꾼다.
  // eslint-disable-next-line react-hooks/set-state-in-effect
  useEffect(() => { if (initial.verified) void refresh(); }, [initial.verified, refresh]);

  function edit(value: string) {
    setDraft(value);
    setInvalid(undefined);
    setMessage(null);
  }

  /** 보내지 않았으면 false. 화면이 입력칸으로 초점을 옮긴다. */
  async function submit(): Promise<boolean> {
    if (pending) return true;
    const nickname = draft.trim();
    const problem = validateNickname(nickname) ?? (nickname === me.nickname ? '지금 쓰는 닉네임과 같습니다.' : undefined);
    setInvalid(problem);
    setMessage(null);
    if (problem) return false;

    setPending(true);
    const sent = me.verified ? await requestNicknameChange(me.id, nickname) : await changeNickname(me.id, nickname);
    if (!sent.ok) setMessage(await explainFailure(sent, nickname));
    else if (me.verified) setRequest(sent.data as NicknameChange);
    else {
      setMe({ ...me, nickname });
      setDraft(nickname);
      setMessage(CHANGED);
    }
    setPending(false);
    return true;
  }

  /** 답을 못 받았어도 저장됐을 수 있고, 다른 탭에서 먼저 신청했을 수도 있다. 지금 상태를 다시 읽는다. */
  async function explainFailure(sent: BffResult, nickname: string): Promise<Message | null> {
    const failure = { text: failureMessage(sent, '저장하지 못했습니다. 다시 시도해 주세요.'), failed: true };
    if (sent.status === 400 || sent.status === 401) return failure;
    const now = await refresh();
    if (now?.me.nickname === nickname) return CHANGED;
    return now?.request?.status === 'PENDING' && now.request.requestedNickname === nickname ? null : failure;
  }

  async function cancel() {
    if (pending || !request) return;
    setPending(true);
    setMessage(null);
    const canceled = await cancelNicknameChange(me.id, request.id);
    if (canceled.ok) {
      setRequest(null);
      setMessage(CANCELED);
    } else {
      const failure = { text: failureMessage(canceled, '취소하지 못했습니다. 다시 시도해 주세요.'), failed: true };
      const now = canceled.status === 401 ? null : await refresh();
      if (now) setDraft(now.me.nickname);
      setMessage(now?.request?.id === request.id && now.request.status === 'CANCELED' ? CANCELED : failure);
    }
    setPending(false);
  }

  return {
    me, draft, request, loadFailed, pending, invalid, message, edit, submit, cancel,
    retry: () => { setLoadFailed(false); void refresh(); },
  };
}
