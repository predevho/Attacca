import { useRef, useState } from 'react';
import { Button } from '@/components/ui/Button';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { RelativeTime } from '@/components/ui/RelativeTime';
import { SectionFailed } from '@/components/ui/SectionFailed';
import { logoutAllDevices, logoutDevice } from '@/features/profile/api/profileApi';
import type { AccountLock } from '@/features/profile/model/accountLock';
import { failureMessage } from '@/lib/failureMessage';
import { useLoad } from '@/lib/useLoad';
import { fullDateTime } from '@/lib/time/kst';
import { useNow } from '@/lib/useNow';

type LoginDevice = {
  id: string;
  device: string;
  clientType: 'WEB';
  loggedInAt: string;
  lastUsedAt: string;
  current: boolean;
};

const ALL = 'all';

/** 로그인한 기기 목록과 로그아웃. `version`이 바뀌면 목록을 다시 읽는다. */
export function LoginDevices({ locked, setLocked, version }: AccountLock & { version: string }) {
  const now = useNow();
  const headingRef = useRef<HTMLHeadingElement | null>(null);
  const { data, status, retry } = useLoad<LoginDevice[]>('/api/bff/me/sessions', version);
  // 로그아웃한 기기는 목록을 다시 읽지 않고 바로 뺀다.
  const [removed, setRemoved] = useState<string[]>([]);
  const [pending, setPending] = useState<string | null>(null);
  const [message, setMessage] = useState<{ text: string; failed: boolean } | null>(null);
  const devices = (data ?? []).filter((device) => !removed.includes(device.id));

  async function logout(device: LoginDevice) {
    if (pending) return;
    setPending(device.id);
    setMessage(null);
    const result = await logoutDevice(device.id);
    setPending(null);
    if (!result.ok) {
      setMessage({ text: failureMessage(result, '로그아웃하지 못했습니다. 다시 시도해 주세요.'), failed: true });
      return;
    }
    setRemoved((ids) => [...ids, device.id]);
    setMessage({ text: `${device.device}에서 로그아웃했습니다.`, failed: false });
    headingRef.current?.focus(); // 누른 버튼이 사라졌다
  }

  async function logoutAll() {
    if (pending || locked) return;
    setPending(ALL);
    setLocked(true);
    setMessage(null);
    const result = await logoutAllDevices();
    // 위쪽 메뉴에 남은 회원 정보까지 사라지도록 화면 전체를 새로 연다. 그때까지 잠가 둔다.
    if (result.ok) { window.location.replace('/login'); return; }
    setPending(null);
    setLocked(false);
    setMessage({ text: failureMessage(result, '로그아웃하지 못했습니다. 다시 시도해 주세요.'), failed: true });
  }

  return (
    <section aria-labelledby="devices-heading" className="mt-10 border-t border-line pt-6">
      <h2 ref={headingRef} tabIndex={-1} id="devices-heading" className="text-lg font-bold outline-none">로그인한 기기</h2>
      <p className="mt-1 text-sm text-ink-muted">모르는 기기가 있으면 로그아웃하고 비밀번호를 바꿔 주세요.</p>

      <div className="mt-4">
        {status === 'loading' && <ListSkeleton rows={2} />}
        {status === 'failed' && <SectionFailed what="기기 목록" onRetry={retry} />}
        {status === 'ready' && (
          <ul className="divide-y divide-line border-y border-line">
            {devices.map((device) => (
              <li key={device.id} className="flex min-h-16 items-center gap-3 py-2">
                <div className="min-w-0 flex-1">
                  <p className="truncate font-semibold">{device.device}</p>
                  {/* 이름이 같은 기기가 둘일 수 있어 로그인한 시각을 함께 보인다. */}
                  <div id={`device-${device.id}`} className="text-[13px] text-ink-muted">
                    <p>{device.current ? '지금 이 기기' : <>마지막 사용 <RelativeTime value={device.lastUsedAt} now={now} /></>}</p>
                    <p>{fullDateTime(device.loggedInAt)} 로그인</p>
                  </div>
                </div>
                {!device.current && (
                  <Button type="button" variant="secondary" aria-label={`${device.device} 로그아웃`} aria-describedby={`device-${device.id}`} loading={pending === device.id}
                    disabled={pending !== null || locked} onClick={() => void logout(device)} className="min-h-11 shrink-0 px-4">로그아웃</Button>
                )}
              </li>
            ))}
          </ul>
        )}
      </div>

      <p role={message?.failed ? 'alert' : 'status'} className={`mt-3 text-sm ${message?.failed ? 'text-danger' : 'text-success'}`}>{message?.text}</p>
      {devices.length > 1 && (
        <Button type="button" variant="secondary" loading={pending === ALL} disabled={pending !== null || locked}
          onClick={() => void logoutAll()} className="mt-1 min-h-11 px-4">이 기기를 포함해 모두 로그아웃</Button>
      )}
    </section>
  );
}
