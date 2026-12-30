'use client';

import { useTheme, type ThemeMode } from './ThemeProvider';

const OPTIONS: { mode: ThemeMode; label: string }[] = [
  { mode: 'light', label: '밝게' },
  { mode: 'dark', label: '어둡게' },
  { mode: 'system', label: '기기 설정' },
];

/** 계정 메뉴 안의 테마 선택. 세 가지를 한 번에 보여준다. */
export function ThemeOptions() {
  const { mode, setMode } = useTheme();
  return (
    <div role="group" aria-label="화면 테마" className="grid grid-cols-3 gap-1 rounded-lg bg-surface-muted p-1">
      {OPTIONS.map((option) => (
        <button
          key={option.mode}
          type="button"
          aria-pressed={mode === option.mode}
          onClick={() => setMode(option.mode)}
          className={`min-h-9 rounded-md text-[13px] ${mode === option.mode ? 'bg-paper font-semibold text-ink' : 'text-ink-muted'}`}
        >
          {option.label}
        </button>
      ))}
    </div>
  );
}
