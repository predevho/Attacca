type ListTailProps = {
  isLoading: boolean;
  error: string | null;
  hasMore: boolean;
  sentinelRef: (el: HTMLDivElement | null) => void;
  retry: () => void;
};

/** 무한 목록의 끝. 다음 쪽을 못 불러와도 이미 받은 항목은 두고, 그 쪽만 다시 읽게 한다. */
export function ListTail({ isLoading, error, hasMore, sentinelRef, retry }: ListTailProps) {
  if (error) {
    return (
      <div role="alert" className="flex items-center justify-center gap-3 border-t border-line py-4 text-sm text-ink-muted">
        다음 목록을 불러오지 못했습니다.
        <button type="button" onClick={retry} className="min-h-11 rounded-lg px-2 font-semibold text-brand">다시 시도</button>
      </div>
    );
  }
  return (
    <>
      {isLoading && <p role="status" className="py-4 text-center text-sm text-ink-faint">더 불러오는 중…</p>}
      {hasMore && <div ref={sentinelRef} className="h-8" />}
    </>
  );
}
