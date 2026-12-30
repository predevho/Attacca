import { fullDateTime } from '@/lib/time/kst';
import { relativeTime } from '@/lib/time/relative';

export function RelativeTime({ value, now }: { value: string; now: Date }) {
  const { text, ago } = relativeTime(value, now);
  return (
    <time dateTime={value} title={fullDateTime(value)} className="whitespace-nowrap text-[13px] text-ink-faint">
      {text}{ago && <span className="sr-only"> 전</span>}
    </time>
  );
}
