import type { InstrumentOption } from '@/lib/recruitment/types';

export function InstrumentPicker({
  options, selected, onToggle,
}: {
  options: InstrumentOption[];
  selected: string[];
  onToggle: (code: string) => void;
}) {
  return (
    <div className="flex flex-wrap gap-2">
      {options.map((o) => {
        const on = selected.includes(o.code);
        return (
          <button key={o.code} type="button" aria-pressed={on} onClick={() => onToggle(o.code)}
            className={`min-h-11 rounded-full px-4 text-sm ${on ? 'border border-ink bg-ink font-semibold text-paper' : 'border border-line text-ink'}`}>
            {o.label}
          </button>
        );
      })}
    </div>
  );
}
