import { part, SEOCHO } from './helpers/recruitment';
import { describe, it, expect } from 'vitest';
import { deadlineLabel } from '@/lib/recruitment/deadline';
import { fullDateTime, kstTime } from '@/lib/time/kst';
import { labelOf, partProgress, sortParts, partSummary } from '@/lib/recruitment/instruments';
import { payText, regionText } from '@/lib/recruitment/conditions';
import { parseListQuery, listHref, searchParams } from '@/lib/recruitment/listQuery';

/** 한국 시각으로 만든 지금. 테스트를 돌리는 컴퓨터의 시간대와 상관없다. */
const at = (kst: string) => new Date(`${kst}:00+09:00`);

describe('deadlineLabel: 마감 표시', () => {
  const now = at('2026-12-29T15:00');

  it.each([
    ['상시', null, '상시 모집', false],
    ['오늘은 시각까지', '2026-12-29T23:59:00', '오늘 23:59 마감', true],
    ['내일', '2026-12-30T09:00:00', '내일 마감', true],
    ['모레부터 남은 날', '2026-12-31T00:00:00', '2일 남음', false],
    ['해를 넘겨도 남은 날', '2027-01-07T12:00:00', '9일 남음', false],
    ['14일까지는 남은 날', '2027-01-12T23:59:00', '14일 남음', false],
    ['15일부터 날짜, 해가 다르면 연도도', '2027-01-13T00:00:00', '2027년 1월 13일 마감', false],
  ])('%s', (_name, deadline, text, urgent) => {
    expect(deadlineLabel(deadline, false, now)).toEqual({ text, urgent, ended: false });
  });

  it('올해 날짜에는 연도를 붙이지 않는다', () => {
    expect(deadlineLabel('2026-12-20T10:00:00', false, at('2026-11-01T10:00')).text).toBe('12월 20일 마감');
  });

  it('마감 시각이 되면 서버 응답이 아직 모집 중이어도 마감으로 본다', () => {
    expect(deadlineLabel('2026-12-29T15:01:00', false, now).text).toBe('오늘 15:01 마감');
    expect(deadlineLabel('2026-12-29T15:00:00', false, now).text).toBe('마감됨');
  });

  it('마감 시각에 초가 있으면 그 초까지 모집 중이다', () => {
    const second = (s: string) => new Date(`2026-12-29T15:00:${s}+09:00`);
    expect(deadlineLabel('2026-12-29T15:00:59', false, second('58')).ended).toBe(false);
    expect(deadlineLabel('2026-12-29T15:00:59', false, second('59')).ended).toBe(true);
    expect(kstTime('2026-12-29T15:00')).toBe(kstTime('2026-12-29T15:00:00.123'));
  });

  it('작성자가 일찍 닫은 공고는 날짜가 남아도 마감이다', () => {
    expect(deadlineLabel('2027-01-07T12:00:00', true, now)).toEqual({ text: '마감됨', urgent: false, ended: true });
    expect(deadlineLabel(null, true, now).text).toBe('마감됨');
  });

  it('날짜는 한국 달력으로 센다 — 한국은 30일 0시 30분, 세계시는 아직 29일', () => {
    expect(deadlineLabel('2026-12-30T23:00:00', false, new Date('2026-12-29T15:30:00Z')).text).toBe('오늘 23:00 마감');
  });

  it('상세에는 요일과 시각까지 보여준다', () => {
    expect(fullDateTime('2027-01-07T23:59:00')).toBe('2027년 1월 7일 (목) 23:59');
  });

  it('서버의 시각 글자를 한국 시각으로 읽는다', () => {
    expect(kstTime('2026-12-29T15:00:00')).toBe(Date.parse('2026-12-29T06:00:00Z'));
  });
});

describe('모집 파트', () => {
  const options = [{ code: 'VIOLIN', label: '바이올린' }, { code: 'VIOLA', label: '비올라' }, { code: 'CELLO', label: '첼로' }, { code: 'FLUTE', label: '플루트' }];

  const codes = (parts: { instrument: string }[]) => parts.map((p) => p.instrument);

  it('서버가 준 순서와 상관없이 늘 같은 순서로 보여준다', () => {
    expect(codes(sortParts([part('CELLO'), part('VIOLIN')], options))).toEqual(['VIOLIN', 'CELLO']);
    expect(codes(sortParts([part('VIOLIN'), part('CELLO')], options))).toEqual(['VIOLIN', 'CELLO']);
  });

  it('고른 파트를 맨 앞에, 모르는 코드를 맨 뒤에 둔다', () => {
    expect(codes(sortParts([part('THEREMIN'), part('VIOLIN'), part('FLUTE')], options, 'FLUTE'))).toEqual(['FLUTE', 'VIOLIN', 'THEREMIN']);
  });

  it('모르는 악기는 코드로 남긴다', () => {
    expect(labelOf('THEREMIN', options)).toBe('THEREMIN');
    expect(partSummary([part('VIOLIN', 1), part('THEREMIN', 2)], options)).toBe('바이올린 1명, THEREMIN 2명');
  });

  it('파트마다 몇 명인지 쓰고, 정하지 않은 파트는 이름만 쓴다', () => {
    expect(partSummary([part('CELLO', 1), part('VIOLIN', 2)], options)).toBe('바이올린 2명, 첼로 1명');
    expect(partSummary([part('VIOLA')], options)).toBe('비올라');
  });

  it('넷부터는 둘만 쓰고 나머지는 개수로 줄인다. 고른 파트는 줄임에 숨지 않는다', () => {
    const four = [part('VIOLIN', 2), part('VIOLA'), part('CELLO', 1), part('FLUTE', 1)];
    expect(partSummary(four.slice(0, 3), options)).toBe('바이올린 2명, 비올라, 첼로 1명');
    expect(partSummary(four, options, 'FLUTE')).toBe('플루트 1명, 바이올린 2명 외 2개');
  });

  it.each([
    ['자리가 남음', part('CELLO', 2, 1, 5), '확정 1/2명 · 지원 5명'],
    ['다 참', part('CELLO', 2, 2, 4), '모집 완료 · 2명 확정'],
    ['인원 미정', part('CELLO', null, 0, 3), '인원 미정 · 지원 3명'],
    ['인원 미정인데 확정이 있음', part('CELLO', null, 1, 3), '인원 미정 · 확정 1명 · 지원 3명'],
  ])('파트가 얼마나 찼는지: %s', (_name, p, text) => expect(partProgress(p)).toBe(text));
});

describe('목록 주소', () => {
  const q = (s: string) => parseListQuery(new URLSearchParams(s));
  const NONE = { scope: 'OPEN' as const, part: '', region: '', pay: '' as const };

  it('주소에서 조건을 읽고, 잘못된 값은 기본값으로 본다', () => {
    expect(q('')).toEqual(NONE);
    expect(q('scope=closed&part=CELLO&region=11650&pay=unpaid')).toEqual({ scope: 'CLOSED', part: 'CELLO', region: '11650', pay: 'UNPAID' });
    expect(q('scope=all')).toEqual({ ...NONE, scope: 'ALL' });
    expect(q('scope=constructor&pay=constructor&region=__proto__')).toEqual(NONE);
    expect(q('scope=what&part=%3Cscript%3E&region=%3Cscript%3E&pay=free')).toEqual(NONE);
  });

  it('기본값은 주소에 쓰지 않는다', () => {
    expect(listHref(NONE)).toBe('/recruitments');
    expect(listHref({ scope: 'CLOSED', part: 'CELLO', region: '11650', pay: 'NEGOTIABLE' }))
      .toBe('/recruitments?scope=closed&part=CELLO&region=11650&pay=negotiable');
  });

  it('고른 조건만 서버에 보낸다', () => {
    expect(searchParams(NONE, null)).toBe('scope=OPEN');
    expect(searchParams({ scope: 'ALL', part: 'CELLO', region: 'ONLINE', pay: 'PAID' }, 'abc_-'))
      .toBe('scope=ALL&instrument=CELLO&region=ONLINE&payType=PAID&cursor=abc_-');
  });
});

describe('지역과 보수 글자', () => {
  it.each([
    ['PAID', '교통비 별도', '유급 · 교통비 별도'],
    ['PAID', null, '유급'],
    ['UNPAID', null, '무급'],
    ['UNPAID', '식사 제공', '무급 · 식사 제공'],
    ['NEGOTIABLE', null, '보수 협의'],
    ['NEGOTIABLE', '회당 5만 원부터', '보수 협의 · 회당 5만 원부터'],
    [null, '회당 5만 원', '회당 5만 원'],
    [null, null, '보수 미기재'],
  ] as const)('보수 %s, %s', (payType, fee, text) => expect(payText({ payType, fee })).toBe(text));

  it('고른 지역을 쓰고, 옛 공고는 적어 둔 위치를 쓴다', () => {
    expect(regionText({ region: SEOCHO, location: '예술의전당 근처' })).toBe('서울특별시 서초구');
    expect(regionText({ region: null, location: '서울 어딘가' })).toBe('서울 어딘가');
    expect(regionText({ region: null, location: null })).toBeNull();
  });
});
