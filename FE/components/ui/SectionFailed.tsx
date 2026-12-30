/** 받침이 있으면 "을", 없으면 "를". */
function withParticle(word: string): string {
  return word + ((word.charCodeAt(word.length - 1) - 0xac00) % 28 === 0 ? '를' : '을');
}

/** 화면 일부만 불러오지 못했을 때. 다른 칸은 그대로 두고 이 칸만 다시 읽는다. `what`은 한글로 끝나는 이름이다. */
export function SectionFailed({ what, onRetry }: { what: string; onRetry: () => void }) {
  return (
    <div role="alert" className="flex flex-wrap items-center gap-x-3 border-t border-line py-3 text-sm text-ink-muted">
      {withParticle(what)} 불러오지 못했습니다.
      <button type="button" aria-label={`${what} 다시 시도`} onClick={onRetry} className="min-h-11 rounded-lg px-2 font-semibold text-brand">다시 시도</button>
    </div>
  );
}
