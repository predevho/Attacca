'use client';

import { useEffect, useRef, useState } from 'react';
import { Button } from '@/components/ui/Button';
import { postBff } from '@/lib/api';
import { failureMessage } from '@/lib/failureMessage';
import { fullDateTime } from '@/lib/time/kst';
import { useNow } from '@/lib/useNow';
import { usableCode } from '@/lib/verification/logic';
import type { Application } from '@/lib/verification/types';

type OwnershipCodeCardProps = {
  memberId: number;
  application: Application;
  onRenewed: (next: Application) => void;
  /** 이미 처리됐을 수 있다. 상태를 다시 읽는다. */
  onOutdated: () => void;
};

/** 심사 중인 신청자에게 계정 확인 코드와 올리는 방법을 보여 준다. */
export function OwnershipCodeCard({ memberId, application, onRenewed, onOutdated }: OwnershipCodeCardProps) {
  const now = useNow();
  const code = usableCode(application, now);
  const [pending, setPending] = useState(false);
  const [message, setMessage] = useState<{ text: string; failed: boolean } | null>(null);
  const [renewed, setRenewed] = useState(false);
  const codeRef = useRef<HTMLParagraphElement | null>(null);

  // 누른 버튼이 사라지므로 새 코드로 초점을 옮긴다.
  useEffect(() => { if (renewed) codeRef.current?.focus(); }, [renewed]);

  async function copy() {
    try {
      await navigator.clipboard.writeText(code!.code);
      setMessage({ text: '코드를 복사했습니다.', failed: false });
    } catch {
      setMessage({ text: '복사하지 못했습니다. 코드를 직접 선택해 복사해 주세요.', failed: true });
    }
  }

  async function renew() {
    setPending(true);
    setMessage(null);
    const r = await postBff<Application>(`/api/bff/verified-performers/applications/${application.id}/ownership-code`, undefined, memberId);
    setPending(false);
    if (r.ok && r.data) { onRenewed(r.data); setRenewed(true); return; }
    setMessage({ text: failureMessage(r, '코드를 받지 못했습니다. 다시 시도해 주세요.'), failed: true });
    if (r.status === 409) onOutdated();
  }

  return (
    <section aria-labelledby="ownership-heading">
      <h2 id="ownership-heading" className="text-lg font-bold">계정 확인</h2>
      {code ? (
        <>
          <p className="mt-1 text-ink-muted">신청서에 적은 활동 링크가 본인의 것인지 확인합니다. 아래 코드를 그 계정의 소개나 게시물에 올려 주세요.</p>
          <div className="mt-4 rounded-lg bg-surface-muted p-4">
            <p ref={codeRef} tabIndex={-1} className="select-all break-all font-mono text-lg font-bold tracking-wide outline-none">{code.code}</p>
            <p className="mt-1 text-[13px] text-ink-muted">{fullDateTime(code.expiresAt)}까지</p>
            <Button type="button" variant="secondary" onClick={() => void copy()} className="mt-3 min-h-11 px-4">코드 복사</Button>
          </div>
          <ul className="mt-4 list-disc space-y-1 pl-5 text-sm text-ink-muted">
            <li>관리자가 직접 확인합니다. 결과가 나올 때까지 지우지 마세요.</li>
            <li>결과가 나오면 지워도 됩니다.</li>
            <li>다른 사람이 보낸 코드는 올리지 마세요. 그 사람이 내 계정으로 인증받을 수 있습니다.</li>
          </ul>
        </>
      ) : (
        <>
          <p className="mt-1 text-ink-muted">
            {application.ownershipCode ? '코드의 기한이 지났습니다. 새 코드를 받아 전에 올린 코드와 바꿔 주세요.' : '활동 링크가 본인의 것인지 확인할 코드를 받아 주세요.'}
          </p>
          <Button type="button" loading={pending} onClick={() => void renew()} className="mt-3 min-h-11 px-4">{application.ownershipCode ? '새 코드 받기' : '코드 받기'}</Button>
        </>
      )}
      <p className="mt-3 text-sm text-ink-muted">올릴 계정이 없으면 그대로 두세요. 관리자가 다른 방법으로 확인할 수 있는지 봅니다.</p>
      <p role={message?.failed ? 'alert' : 'status'} className={`mt-3 text-sm empty:hidden ${message?.failed ? 'text-danger' : 'text-success'}`}>{message?.text}</p>
    </section>
  );
}
