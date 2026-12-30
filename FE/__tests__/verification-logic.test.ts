import { describe, it, expect } from 'vitest';
import {
  usableCode, validateApply, validateReason, validateGrant,
  statusLabel, canReapply, toApplyRequest, toGrantRequest, isHttpUrl,
} from '@/lib/verification/logic';
import type { ApplyFormValues } from '@/lib/verification/types';

const base: ApplyFormValues = { statement: '오케스트라 5년 활동했습니다', evidenceUrls: [], agreedPublicProfile: true };

describe('usableCode', () => {
  const ownershipCode = { code: 'ATTA-2222-3333-4444', expiresAt: '2027-01-06T09:00:00' };
  it('한국 시각으로 기한 전까지만 쓴다', () => {
    expect(usableCode({ ownershipCode }, new Date('2027-01-05T23:59:59Z'))).toBe(ownershipCode);
    expect(usableCode({ ownershipCode }, new Date('2027-01-06T00:00:00Z'))).toBeNull();
    expect(usableCode({ ownershipCode: null }, new Date(0))).toBeNull();
  });
});

describe('validateApply', () => {
  it('유효하면 null', () => expect(validateApply(base)).toBeNull());
  it('사유 없으면 에러', () => expect(validateApply({ ...base, statement: '  ' })).toMatchObject({ field: 'statement' }));
  it('사유 1000자 초과 에러', () => expect(validateApply({ ...base, statement: 'a'.repeat(1001) })).toMatchObject({ field: 'statement' }));
  it('링크 11개(빈 값 제외) 초과 에러', () =>
    expect(validateApply({ ...base, evidenceUrls: Array(11).fill('http://x') })).toMatchObject({ field: 'evidenceUrls' }));
  it('빈 링크는 개수에서 제외', () =>
    expect(validateApply({ ...base, evidenceUrls: ['http://x', '', '  '] })).toBeNull());
  it('http(s) 아닌 링크는 에러', () =>
    expect(validateApply({ ...base, evidenceUrls: ['', 'https://a.com', 'javascript:alert(1)'] })).toMatchObject({ field: 'evidenceUrls', index: 2 }));
  it('주소 가운데 공백이 있으면 에러 — 서버도 받지 않는다', () =>
    expect(validateApply({ ...base, evidenceUrls: ['https://a.com/x y'] })).toMatchObject({ index: 0 }));
  it('링크는 앞뒤 공백을 빼고 500자까지', () => {
    const url = (length: number) => 'https://a.com/'.padEnd(length, 'x');
    expect(validateApply({ ...base, evidenceUrls: [` ${url(500)} `] })).toBeNull();
    expect(validateApply({ ...base, evidenceUrls: ['', url(501)] })).toMatchObject({ field: 'evidenceUrls', index: 1 });
  });
  it('https 링크는 통과', () =>
    expect(validateApply({ ...base, evidenceUrls: ['https://a.com'] })).toBeNull());
});

describe('isHttpUrl', () => {
  it('http/https만 true', () => {
    expect(isHttpUrl('http://a')).toBe(true);
    expect(isHttpUrl('https://a')).toBe(true);
    expect(isHttpUrl(' https://a ')).toBe(true);
    expect(isHttpUrl('javascript:alert(1)')).toBe(false);
    expect(isHttpUrl('ftp://a')).toBe(false);
    expect(isHttpUrl('a.com')).toBe(false);
  });
});

describe('validateReason', () => {
  it('사유 없으면 에러', () => expect(validateReason('  ')).toMatch(/사유/));
  it('500자 초과 에러', () => expect(validateReason('a'.repeat(501))).toMatch(/500자/));
  it('유효하면 null', () => expect(validateReason('증빙 부족')).toBeNull());
});

describe('validateGrant', () => {
  it('빈 id 에러', () => expect(validateGrant({ memberId: '', checkedEvidence: '이메일', reason: '' })).toMatchObject({ field: 'memberId' }));
  it('0/음수 에러', () => expect(validateGrant({ memberId: '0', checkedEvidence: '이메일', reason: '' })).toMatchObject({ field: 'memberId' }));
  it.each(['1e2', '0x10', '1.5', '-3', '99999999999999999999'])('%s는 회원 번호가 아니다', (memberId) =>
    expect(validateGrant({ memberId, checkedEvidence: '이메일', reason: '' })).toMatchObject({ field: 'memberId' }));
  it('확인한 내용이 없으면 에러', () => expect(validateGrant({ memberId: '5', checkedEvidence: ' ', reason: '' })).toMatchObject({ field: 'checkedEvidence' }));
  it('다 적으면 null', () => expect(validateGrant({ memberId: '5', checkedEvidence: '이메일', reason: '' })).toBeNull());
});

describe('statusLabel', () => {
  it('PENDING→심사 중', () => expect(statusLabel('PENDING')).toBe('심사 중'));
  it('APPROVED→승인됨', () => expect(statusLabel('APPROVED')).toBe('승인됨'));
});

describe('canReapply', () => {
  it('REJECTED/REVOKED만 true', () => {
    expect(canReapply('REJECTED')).toBe(true);
    expect(canReapply('REVOKED')).toBe(true);
    expect(canReapply('PENDING')).toBe(false);
    expect(canReapply('APPROVED')).toBe(false);
  });
});

describe('toApplyRequest', () => {
  it('빈/공백 링크 제거 + trim', () =>
    expect(toApplyRequest({ statement: 's', evidenceUrls: [' http://a ', '', '  '], agreedPublicProfile: true }))
      .toEqual({ statement: 's', evidenceUrls: ['http://a'], agreedPublicProfile: true }));
});

describe('toGrantRequest', () => {
  it('memberId 숫자화, 빈 reason은 null', () =>
    expect(toGrantRequest({ memberId: '7', checkedEvidence: ' 이메일 ', reason: '  ' })).toEqual({ memberId: 7, checkedEvidence: '이메일', reason: null }));
  it('reason 있으면 그대로', () =>
    expect(toGrantRequest({ memberId: '7', checkedEvidence: '이메일', reason: '수상 이력' })).toEqual({ memberId: 7, checkedEvidence: '이메일', reason: '수상 이력' }));
});
