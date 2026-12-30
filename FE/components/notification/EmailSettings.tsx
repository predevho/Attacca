'use client';

import { useState } from 'react';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { putBff } from '@/lib/api';
import { failureMessage } from '@/lib/failureMessage';
import type { EmailSetting, EmailTopic } from '@/lib/notification/types';
import { useLoad } from '@/lib/useLoad';

const TOPICS: { topic: EmailTopic; label: string; description: string }[] = [
  { topic: 'RECRUITMENT_RESULT', label: '지원 결과', description: '내 지원이 수락되거나 거절되었을 때' },
  { topic: 'RECRUITMENT_CANCELLATION', label: '참여 취소', description: '확정된 참여를 상대가 취소했을 때' },
  { topic: 'VERIFICATION', label: '연주자 인증', description: '인증이 승인, 거절되거나 회수되었을 때' },
  { topic: 'NICKNAME', label: '닉네임 변경', description: '닉네임 변경 신청의 심사가 끝났을 때' },
  { topic: 'MODERATION', label: '공연 숨김', description: '관리자가 내 공연을 숨기거나 다시 공개했을 때' },
];

/** 메일로 받을 알림. 누르는 대로 저장한다. */
export function EmailSettings({ account }: { account: number }) {
  const { data, status, retry } = useLoad<EmailSetting[]>('/api/bff/notifications/email-settings', '', account);
  // 서버가 받아들인 변경만 담는다. 보내는 동안에는 누른 상태를 먼저 보여준다.
  const [saved, setSaved] = useState<Partial<Record<EmailTopic, boolean>>>({});
  const [saving, setSaving] = useState<{ topic: EmailTopic; enabled: boolean } | null>(null);
  const [message, setMessage] = useState<{ text: string; failed: boolean } | null>(null);

  if (status === 'loading') return <ListSkeleton rows={4} />;
  if (status === 'failed' || !data) return <LoadFailed message="설정을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요." onRetry={retry} />;

  const isOn = (topic: EmailTopic) => (saving?.topic === topic ? saving.enabled
    : saved[topic] ?? data.find((setting) => setting.topic === topic)?.enabled ?? true);

  async function toggle(topic: EmailTopic, label: string) {
    if (saving) return;
    const enabled = !isOn(topic);
    setSaving({ topic, enabled });
    setMessage(null);
    const r = await putBff(`/api/bff/notifications/email-settings/${topic}`, { enabled }, account);
    setSaving(null);
    if (!r.ok) { setMessage({ text: failureMessage(r, '저장하지 못했습니다. 다시 시도해 주세요.'), failed: true }); return; }
    setSaved((prev) => ({ ...prev, [topic]: enabled }));
    setMessage({ text: `${label} 메일을 ${enabled ? '받습니다' : '받지 않습니다'}.`, failed: false });
  }

  return (
    <>
      <ul className="divide-y divide-line border-y border-line">
        {TOPICS.map(({ topic, label, description }) => (
          <li key={topic}>
            <label className="flex min-h-16 cursor-pointer items-center justify-between gap-4 py-3">
              <span>
                <span className="block font-semibold">{label}</span>
                <span id={`topic-${topic}`} className="block text-sm text-ink-muted">{description}</span>
              </span>
              <span className="relative inline-flex shrink-0">
                <input type="checkbox" role="switch" aria-label={`${label} 메일`} aria-describedby={`topic-${topic}`} checked={isOn(topic)}
                  aria-disabled={saving !== null || undefined} onChange={() => void toggle(topic, label)}
                  className="peer h-7 w-12 cursor-pointer appearance-none rounded-full border border-ink-faint bg-surface-muted checked:border-brand checked:bg-brand focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus" />
                <span aria-hidden="true" className="pointer-events-none absolute left-1 top-1 size-5 rounded-full bg-ink-faint transition-transform peer-checked:translate-x-5 peer-checked:bg-on-brand motion-reduce:transition-none" />
              </span>
            </label>
          </li>
        ))}
      </ul>
      <p role={message?.failed ? 'alert' : 'status'} className={`mt-3 min-h-5 text-sm ${message?.failed ? 'text-danger' : 'text-success'}`}>{message?.text}</p>
    </>
  );
}
