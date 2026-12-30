import { useRef, useState } from 'react';
import { requestWithdrawal, sendWithdrawalCode } from '@/features/profile/api/profileApi';
import type { AccountLock } from '@/features/profile/model/accountLock';
import type { Me } from '@/lib/feed/types';
import { failureMessage } from '@/lib/failureMessage';

/** 비밀번호가 있으면 비밀번호로, 카카오로만 가입했으면 메일로 받은 코드로 본인을 확인하고 탈퇴를 신청한다. */
export function useMemberWithdrawal({ id, hasPassword }: Pick<Me, 'id' | 'hasPassword'>, { locked, setLocked }: AccountLock) {
  const inputRef = useRef<HTMLInputElement | null>(null);
  const [open, setOpen] = useState(false);
  const [secret, setSecret] = useState('');
  const [codeSent, setCodeSent] = useState(false);
  const [pending, setPending] = useState<'send' | 'request' | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [status, setStatus] = useState('');

  async function sendCode() {
    setPending('send');
    setError(null);
    setStatus('');
    const response = await sendWithdrawalCode(id);
    setPending(null);
    if (!response.ok) { setError(failureMessage(response, '메일을 보내지 못했습니다. 다시 시도해 주세요.')); return; }
    setCodeSent(true);
    setSecret('');
    setStatus('가입한 이메일로 코드를 보냈습니다. 오지 않으면 스팸함을 확인해 주세요.');
  }

  async function request() {
    if (locked || pending) return;
    if (!hasPassword && !codeSent) return;
    if (hasPassword ? !secret : !/^\d{6}$/.test(secret)) {
      setError(hasPassword ? '비밀번호를 입력해 주세요.' : '메일로 받은 여섯 자리 숫자를 입력해 주세요.');
      inputRef.current?.focus();
      return;
    }
    setPending('request');
    setLocked(true);
    setError(null);
    const response = await requestWithdrawal(id, hasPassword ? { password: secret } : { code: secret });
    // 화면 전체를 새로 열어야 위쪽 메뉴에 남은 회원 정보까지 사라진다. 그때까지 잠가 두고, 뒤로 가기로 돌아올 자리도 남기지 않는다.
    if (response.ok) { window.location.replace('/login?withdrawn=1'); return; }
    setPending(null);
    setLocked(false);
    setError(failureMessage(response, '탈퇴를 신청하지 못했습니다. 다시 시도해 주세요.'));
    inputRef.current?.focus();
  }

  function close() {
    setOpen(false);
    setSecret('');
    setCodeSent(false);
    setError(null);
    setStatus('');
  }

  return { inputRef, open, secret, codeSent, pending, error, status, setOpen, setSecret, sendCode, request, close };
}
