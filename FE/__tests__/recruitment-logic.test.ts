import { part, SEOCHO } from './helpers/recruitment';
import { describe, it, expect } from 'vitest';
import {
  validatePosting, applicationStatusLabel, toPostingRequest, toFormValues,
} from '@/lib/recruitment/logic';
import type { PostingFormValues, Posting } from '@/lib/recruitment/types';

const base: PostingFormValues = {
  region: '11650', payType: 'PAID', title: '피아노 반주자 구합니다', description: '', parts: [{ instrument: 'PIANO', headcount: '2' }],
  location: '서울', fee: '협의', deadline: '',
};

describe('validatePosting', () => {
  it('유효하면 null', () => expect(validatePosting(base)).toBeNull());
  it('제목 없으면 에러', () => expect(validatePosting({ ...base, title: '  ' })).toEqual({ field: 'title', message: expect.stringMatching(/제목/) }));
  it('악기 0개면 에러', () => expect(validatePosting({ ...base, parts: [] })).toEqual({ field: 'parts', message: expect.stringMatching(/파트/) }));
  it('제목 100자 초과 에러', () => expect(validatePosting({ ...base, title: 'a'.repeat(101) })).toEqual({ field: 'title', message: expect.stringMatching(/100자/) }));
  const count = (headcount: string) => ({ ...base, parts: [{ instrument: 'VIOLIN', headcount: '1' }, { instrument: 'PIANO', headcount }] });
  it.each(['0', '1.5', '1e2', '-1', '두 명', '1000'])('모집 인원 %s는 받지 않고, 어느 파트인지 알린다', (headcount) => {
    expect(validatePosting(count(headcount))).toEqual({ field: 'parts', instrument: 'PIANO', message: expect.stringMatching(/인원/) });
  });
  it.each(['', ' ', '1', '999'])('모집 인원 "%s"는 받는다', (headcount) => expect(validatePosting(count(headcount))).toBeNull());
  it('지역과 보수는 꼭 고른다', () => {
    expect(validatePosting({ ...base, region: '', payType: '' })).toEqual({ field: 'region', message: '활동 지역을 골라 주세요.' });
    expect(validatePosting({ ...base, payType: '' })).toEqual({ field: 'payType', message: '보수를 골라 주세요.' });
  });
  it('화면에서 위에 있는 칸의 오류를 먼저 알린다', () => {
    expect(validatePosting({ ...count('0'), title: '' })?.field).toBe('title');
    expect(validatePosting({ ...count('0'), description: 'a'.repeat(2001) })?.field).toBe('parts');
  });
});

describe('applicationStatusLabel', () => {
  it('PENDING→대기 중', () => expect(applicationStatusLabel('PENDING')).toBe('대기 중'));
  it('ACCEPTED→수락됨', () => expect(applicationStatusLabel('ACCEPTED')).toBe('수락됨'));
  it('CANCELED→취소됨', () => expect(applicationStatusLabel('CANCELED')).toBe('취소됨'));
});

describe('toPostingRequest', () => {
  it('빈 값은 null, 인원은 숫자, deadline 빈 값은 null', () => {
    expect(toPostingRequest({ ...base, description: '', location: '', fee: '', parts: [{ instrument: 'PIANO', headcount: ' ' }, { instrument: 'CELLO', headcount: '3' }], deadline: '' }))
      .toEqual({ title: base.title, description: null, parts: [{ instrument: 'PIANO', headcount: null }, { instrument: 'CELLO', headcount: 3 }], region: '11650', location: null, payType: 'PAID', fee: null, deadline: null, attachmentIds: [] });
  });
  it('deadline 값은 그대로 전달', () =>
    expect(toPostingRequest({ ...base, deadline: '2026-09-01T19:30' }).deadline).toBe('2026-09-01T19:30'));
});

describe('toFormValues', () => {
  it('Posting을 폼 값으로(널→빈문자열, deadline 16자 슬라이스)', () => {
    const p = { title: 'T', description: null, parts: [part('VIOLIN'), part('CELLO', 2, 1)], region: SEOCHO, payType: 'UNPAID',
      location: null, fee: null, deadline: '2026-09-01T19:30:00' } as Posting;
    expect(toFormValues(p)).toEqual({ title: 'T', description: '', parts: [{ instrument: 'VIOLIN', headcount: '' }, { instrument: 'CELLO', headcount: '2' }], region: '11650', payType: 'UNPAID',
      location: '', fee: '', deadline: '2026-09-01T19:30' });
  });
});

describe('지역을 고르기 전의 공고', () => {
  it('수정 폼에서 지역과 보수를 비워 두어 새로 고르게 한다', () => {
    expect(toFormValues({ parts: [], region: null, payType: null, deadline: null } as unknown as Posting)).toMatchObject({ region: '', payType: '' });
  });
});

describe('수정 폼의 마감 값', () => {
  const value = (deadline: string) => toFormValues({ deadline, parts: [] } as unknown as Posting).deadline;
  it('0초는 분까지만 쓰고, 초가 있으면 저장할 때 바뀌지 않게 남긴다', () => {
    expect(value('2026-12-29T15:00:00')).toBe('2026-12-29T15:00');
    expect(value('2026-12-29T15:00')).toBe('2026-12-29T15:00');
    expect(value('2026-12-29T15:00:59')).toBe('2026-12-29T15:00:59');
  });
});
