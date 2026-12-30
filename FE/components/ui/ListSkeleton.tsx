/** 첫 목록을 기다리는 동안 자리를 잡아 둔다. 내용이 들어올 때 화면이 덜 움직인다. */
export function ListSkeleton({ rows = 4 }: { rows?: number }) {
  return (
    <div role="status" className="motion-safe:animate-pulse">
      <span className="sr-only">불러오는 중…</span>
      {Array.from({ length: rows }, (_, i) => (
        <div key={i} aria-hidden="true" className="border-t border-line py-4">
          <div className="h-4 w-1/3 rounded bg-surface-muted" />
          <div className="mt-2.5 h-5 w-4/5 rounded bg-surface-muted" />
          <div className="mt-2.5 h-4 w-1/2 rounded bg-surface-muted" />
        </div>
      ))}
    </div>
  );
}
