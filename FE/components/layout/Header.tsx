'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { usePathname, useRouter } from 'next/navigation';
import { getBff, postBff } from '@/lib/api';
import { clearOutboxes } from '@/lib/chat/outbox';
import { likeStore } from '@/lib/feed/likeStore';
import { announcedMember, announceMember, onMemberChange } from '@/lib/auth/memberTabs';
import { NAV_ITEMS, isActive, shouldShowHeader } from '@/lib/layout/header';
import { reloadPage } from '@/lib/reloadPage';
import type { Me } from '@/lib/feed/types';
import { AccountMenu } from '@/components/layout/AccountMenu';
import { NotificationBell } from '@/components/notification/NotificationBell';
import { ThemeControl } from '@/components/theme/ThemeControl';

/** 신원 상태: undefined=아직 모름, null=비로그인, Me=로그인. */
type Identity = Me | null | undefined;

/**
 * 전역 헤더. 루트 레이아웃에 배치하며 회원가입 화면만 렌더를 건너뛴다.
 *
 * 홈이 공개 랜딩이 되면서 **비로그인 방문자에게도 헤더를 보여준다**(로그인·회원가입 버튼).
 * 이전에는 신원을 못 얻으면 아무것도 그리지 않았는데, 그러면 공개 홈에 헤더가 사라져
 * 방문자가 로그인할 방법이 없다.
 *
 * 신원을 아직 모르는 동안에는 오른쪽만 비워 둔다 — 로그인/로그아웃 상태가 번갈아 번쩍이지 않게.
 */
export function Header() {
  const router = useRouter();
  const pathname = usePathname();
  const visible = shouldShowHeader(pathname);
  const [me, setMe] = useState<Identity>(undefined);
  // 종이 로그인이 끝났거나 계정이 바뀐 것을 알아채면 올려서 신원을 다시 읽는다.
  const [recheck, setRecheck] = useState(0);
  const recheckMe = useCallback(() => setRecheck((n) => n + 1), []);
  // 이 탭이 알고 있는 회원. 다른 탭의 알림과 바로 비교하도록 응답을 받은 자리에서 함께 바꾼다.
  const myIdRef = useRef<number | null>(null);

  useEffect(() => {
    // 헤더가 보이는 공개/로그인 화면에서 신원 상태를 확인한다.
    if (!visible) return;
    let cancelled = false;
    // 서버 오류는 로그아웃이 아니다. 이미 로그인한 것을 알고 있으면 그대로 두고, 처음이면 비로그인으로 본다.
    const keepKnown = () => setMe((known) => known ?? null);
    // 네트워크 레벨 reject까지 삼킨다. 헤더 때문에 페이지 전체가 죽으면 안 된다.
    getBff<Me>('/api/bff/me/identity')
      .then((res) => {
        if (cancelled) return;
        if (res.ok) {
          const member = res.data as Me;
          setMe(member);
          myIdRef.current = member.id;
          likeStore.belongsTo(member.id);
          announceMember(member.id);
        }
        else if (res.status === 401) { setMe(null); myIdRef.current = null; likeStore.clear(); announceMember(null); }
        else keepKnown();
      })
      .catch(() => { if (!cancelled) keepKnown(); });
    return () => { cancelled = true; };
  }, [visible, pathname, recheck]);

  // 다른 탭에서 로그아웃하거나 다른 회원으로 로그인하면 쿠키가 함께 바뀐다.
  // 앞 회원의 대화와 글이 남거나 새 회원의 것과 섞이지 않게 화면 전체를 다시 불러온다.
  useEffect(() => {
    const check = (id: number | null) => {
      if (myIdRef.current === null || id === myIdRef.current) return;
      myIdRef.current = null; // 한 번만 다시 불러온다
      likeStore.clear();
      reloadPage();
    };
    // 멈춰 있던 탭은 알림을 놓칠 수 있어 돌아왔을 때도 비교한다. 값이 없으면 저장소를 못 쓰는 것일 수 있어 넘어간다.
    const checkOnReturn = () => {
      const id = document.visibilityState === 'visible' ? announcedMember() : null;
      if (id !== null) check(id);
    };
    const stop = onMemberChange(check);
    document.addEventListener('visibilitychange', checkOnReturn);
    window.addEventListener('pageshow', checkOnReturn);
    return () => {
      stop();
      document.removeEventListener('visibilitychange', checkOnReturn);
      window.removeEventListener('pageshow', checkOnReturn);
    };
  }, []);

  async function onLogout() {
    myIdRef.current = null;
    announceMember(null);
    clearOutboxes();
    likeStore.clear(); // 기다리던 좋아요가 다음에 로그인한 계정으로 나가지 않게 한다
    const result = await postBff('/api/bff/logout');
    if (!result.ok) {
      window.alert(result.message ?? '서버 세션 철회를 확인하지 못했습니다.');
    }
    setMe(null);
    router.replace('/login');
    router.refresh();
  }

  if (!visible) return null;

  return (
    <header className="bg-header text-on-header">
      <div className="mx-auto flex h-14 max-w-5xl items-center gap-6 px-4">
        <Link href="/" className="text-xl font-bold tracking-tight">Attacca</Link>
        {/* 모바일에서는 하단 탭(TabBar)이 이 메뉴를 대신한다. */}
        <nav aria-label="주요 메뉴" className="hidden md:block">
          <ul className="flex items-center gap-5 text-[15px]">
            {NAV_ITEMS.map((item) => {
              const active = isActive(pathname, item.href);
              return (
                <li key={item.href}>
                  <Link href={item.href} aria-current={active ? 'page' : undefined}
                    className={`inline-flex min-h-11 items-center ${active ? 'font-bold' : 'text-ink-muted hover:text-ink'}`}>
                    {item.label}
                  </Link>
                </li>
              );
            })}
          </ul>
        </nav>

        <div className="ml-auto flex items-center gap-1 text-sm">
          {me === null && (
            <>
              <ThemeControl />
              <Link href="/login" className="inline-flex min-h-11 items-center px-2">로그인</Link>
              <Link href="/signup" className="inline-flex min-h-9 items-center rounded-lg bg-ink px-3 font-semibold text-paper">회원가입</Link>
            </>
          )}
          {/* 화면을 옮기면 key가 바뀌어 메뉴가 닫힌 상태로 다시 시작한다. */}
          {me && <NotificationBell account={me.id} pathname={pathname} onEnded={recheckMe} />}
          {me && <AccountMenu key={pathname} me={me} pathname={pathname} onLogout={onLogout} />}
        </div>
      </div>
    </header>
  );
}
