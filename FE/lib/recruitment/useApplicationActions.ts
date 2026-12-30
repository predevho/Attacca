'use client';

import { useState } from 'react';
import { postBff } from '@/lib/api';
import { mergeCursorPage } from '@/lib/feed/logic';
import type { CursorPage } from '@/lib/feed/types';
import type { Application } from '@/lib/recruitment/types';

export type ApplicationAction = 'accept' | 'reject' | 'withdraw' | 'cancel';
/** 어느 지원을 처리하다 실패했는지. 그 줄에 이유를 보여준다. */
export type ApplicationError = { id: number; message: string };

type ApplicationPage = CursorPage<Application, string>;
type FetchPage = (cursor: string | null) => Promise<ApplicationPage | null>;

type Options = {
  list: {
    items: Application[];
    setItems: (update: (current: Application[]) => Application[]) => void;
    reset: (page: ApplicationPage) => void;
  };
  fetchPage: FetchPage;
  /** 이 화면을 보고 있는 회원. 그사이 다른 계정으로 바뀌었으면 서버가 거절한다. */
  account: number;
  /** 공고의 확정·지원 인원이 달라졌을 수 있을 때 부른다. */
  onChanged?: () => Promise<unknown>;
};

/** 화면에 있던 지원이 모두 나올 때까지 처음부터 다시 읽는다. 뒤쪽 줄에서 쓰던 취소 사유를 잃지 않게 한다. 실패하면 null. */
async function reread(shown: Application[], fetchPage: FetchPage): Promise<ApplicationPage | null> {
  let page = await fetchPage(null);
  const missing = ({ items }: ApplicationPage) => shown.some((s) => !items.some((a) => a.id === s.id));
  while (page && page.nextCursor !== null && missing(page)) {
    const next = await fetchPage(page.nextCursor);
    page = next && mergeCursorPage(page, next);
  }
  return page;
}

/**
 * 지원 하나를 수락·거절·철회·취소한다. 작성자의 지원자 목록과 내 지원 목록이 함께 쓴다.
 *
 * 화면의 상태를 추측해서 바꾸지 않고 서버가 돌려준 지원으로 바꾼다.
 * 409는 다른 곳에서 먼저 상태가 바뀌었다는 뜻이므로 목록과 공고를 다시 읽는다.
 */
export function useApplicationActions({ list, fetchPage, account, onChanged }: Options) {
  // 응답이 오기 전에 같은 지원을 두 번 처리하지 않게 한다.
  const [pendingId, setPendingId] = useState<number | null>(null);
  const [error, setError] = useState<ApplicationError | null>(null);

  async function act(id: number, action: ApplicationAction, body?: unknown): Promise<boolean> {
    if (pendingId !== null) return false;
    setPendingId(id);
    setError(null);
    const r = await postBff<Application>(`/api/bff/recruitments/applications/${id}/${action}`, body, account);
    if (r.ok) {
      const changed = r.data as Application;
      list.setItems((current) => current.map((a) => (a.id === id ? changed : a)));
      setPendingId(null);
      void onChanged?.();
      return true;
    }
    setError({ id, message: r.message ?? '처리하지 못했습니다. 다시 시도해 주세요.' });
    if (r.status === 409) {
      const [page] = await Promise.all([reread(list.items, fetchPage), onChanged?.()]);
      if (page) list.reset(page);
    }
    setPendingId(null);
    return false;
  }

  return { pendingId, error, act };
}
