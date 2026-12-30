/** 인증 연주자 표시. 이름 옆에 붙는 작은 체크 표시이며, 화면 읽기 프로그램은 "인증 연주자"로 읽는다. */
export function VerifiedMark() {
  return (
    <svg role="img" aria-label="인증 연주자" viewBox="0 0 16 16" className="inline-block size-[0.95em] shrink-0 align-[-0.12em] text-brand">
      <circle cx="8" cy="8" r="8" fill="currentColor" />
      <path d="M4.6 8.3l2.3 2.3 4.5-4.9" fill="none" stroke="var(--paper)" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}
