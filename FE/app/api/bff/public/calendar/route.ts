import { NextResponse } from 'next/server';
import type { CursorPage } from '@/lib/feed/types';
import { toCalendarEntries } from '@/lib/home/logic';
import type { PageResponse, PublicNotice, PublicPerformance } from '@/lib/home/types';
import { beFetch, type BeResult } from '@/lib/server/beClient';

const PAGE_SIZE = 50;
/** 한 달에 이보다 많으면 잘못된 데이터로 보고 실패로 다룬다. 일부만 보여 주지 않는다. */
const MAX_PAGES = 10;

type Page<T> = { items: T[]; next: string | null };

/** 한 달 치를 끝까지 읽는다. 첫 쪽만 읽으면 일정이 많은 달의 월말 일정이 말없이 빠진다. */
async function readAll<T, R>(path: string, toPage: (data: R) => Page<T>): Promise<{ items: T[] } | { failure: BeResult }> {
  const items: T[] = [];
  let next: string | null = '';
  for (let page = 0; page < MAX_PAGES && next !== null; page += 1) {
    const result: BeResult = await beFetch(`${path}&size=${PAGE_SIZE}${next}`);
    if (!result.ok || !result.data) return { failure: result };
    const read: Page<T> = toPage(result.data as R);
    items.push(...read.items);
    next = read.next;
  }
  return next === null ? { items } : { failure: { ok: false, status: 502, data: null, message: null } };
}

const performancePage = (data: CursorPage<PublicPerformance, string>) => ({
  items: data.items,
  next: data.nextCursor && `&cursor=${encodeURIComponent(data.nextCursor)}`,
});
const noticePage = (data: PageResponse<PublicNotice>) => ({ items: data.content, next: data.last ? null : `&page=${data.page + 1}` });

/**
 * 홈 달력용 합본. 공연과 공지 일정을 각각 공개 조회로 받아 한 벌로 합친다.
 *
 * 이 합성이 BE가 아니라 여기 있는 이유는 ARCHITECTURE-CONSTITUTION §2 —
 * "BE는 화면(뷰) 로직을 갖지 않는다". BE는 도메인별 범위 조회만 제공하고,
 * 화면 형태로 엮는 일은 FE 쪽 계층인 BFF가 한다.
 */
export async function GET(request: Request) {
  const { searchParams } = new URL(request.url);
  const from = searchParams.get('from');
  const to = searchParams.get('to');
  if (!from || !to) {
    return NextResponse.json(
      { ok: false, data: null, message: '조회 범위(from, to)가 필요합니다.' },
      { status: 400 },
    );
  }

  const range = `scope=SCHEDULED&from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`;
  const [performances, notices] = await Promise.all([
    readAll(`/api/v1/public/performances?${range}`, performancePage),
    readAll(`/api/public/notices?${range}`, noticePage),
  ]);

  // 한쪽만 실패해도 반쪽짜리 달력을 그리지 않는다 — 빠진 일정이 "없는 일정"으로 보이면 안 된다.
  if ('failure' in performances) return failed(performances.failure);
  if ('failure' in notices) return failed(notices.failure);

  return NextResponse.json({ ok: true, data: toCalendarEntries(performances.items, notices.items), message: null }, { status: 200 });
}

function failed({ ok, status, message }: BeResult) {
  return NextResponse.json(
    { ok: false, data: null, message: message ?? '일정을 불러오지 못했습니다.' },
    { status: ok || !status ? 502 : status },
  );
}
