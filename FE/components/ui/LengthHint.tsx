/** 글자 수. 한도에 가까워질 때(80%)만 보인다. */
export function LengthHint({ id, length, max }: { id: string; length: number; max: number }) {
  return (
    <span id={id} className={`text-xs tabular-nums ${length >= max ? 'text-danger' : 'text-ink-faint'}`}>
      {length >= max * 0.8 ? `${length}/${max}자` : <span className="sr-only">최대 {max}자</span>}
    </span>
  );
}
