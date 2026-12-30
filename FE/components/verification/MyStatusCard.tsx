import type { Ref } from 'react';
import { ExternalLinks } from '@/components/verification/ExternalLinks';
import { kstParts } from '@/lib/time/kst';
import { statusLabel } from '@/lib/verification/logic';
import type { Application } from '@/lib/verification/types';

const TITLE: Record<Application['status'], string> = {
  PENDING: '심사 중입니다',
  APPROVED: '인증 연주자입니다',
  REJECTED: '승인되지 않았습니다',
  REVOKED: '인증이 철회되었습니다',
};

function dayText(value: string): string {
  const { year, month, day } = kstParts(value);
  return `${year}년 ${month}월 ${day}일`;
}

type MyStatusCardProps = {
  application: Application;
  /** 신청한 뒤 이 제목으로 초점을 옮긴다. */
  headingRef?: Ref<HTMLHeadingElement>;
  /** 아래 신청서에 같은 내용이 채워져 있으면 감춘다. */
  showContent?: boolean;
};

export function MyStatusCard({ application, headingRef, showContent = true }: MyStatusCardProps) {
  const { status, statement, evidenceUrls, decisionReason, createdAt, decidedAt } = application;
  return (
    <section aria-label={`상태: ${statusLabel(status)}`} className="border-y border-line py-5">
      <h2 ref={headingRef} tabIndex={-1} className="text-lg font-bold outline-none">{TITLE[status]}</h2>
      <p className="mt-1 text-sm text-ink-muted">
        {status === 'PENDING' ? `${dayText(createdAt)}에 신청했습니다. 결과가 나오면 여기에 표시됩니다.` : decidedAt && `${dayText(decidedAt)}에 처리되었습니다.`}
      </p>
      {decisionReason && (
        <div className="mt-4">
          <h3 className="text-sm font-semibold">관리자가 남긴 말</h3>
          <p className="mt-1 whitespace-pre-wrap wrap-anywhere">{decisionReason}</p>
        </div>
      )}
      {showContent && statement && (
        <div className="mt-4">
          <h3 className="text-sm font-semibold">지원 사유</h3>
          <p className="mt-1 whitespace-pre-wrap wrap-anywhere">{statement}</p>
        </div>
      )}
      {showContent && evidenceUrls.length > 0 && (
        <div className="mt-4">
          <h3 className="text-sm font-semibold">활동 링크</h3>
          <ExternalLinks urls={evidenceUrls} />
        </div>
      )}
    </section>
  );
}
