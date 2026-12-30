'use client';

import { useCallback, useEffect, useState } from 'react';
import { getBff } from '@/lib/api';
import type { InstrumentOption } from '@/lib/recruitment/types';

/** 악기 선택지. 받기 전에는 `loaded`가 false이고, 불러오지 못했을 때만 `retry`가 있다. */
export function useInstrumentOptions(): { options: InstrumentOption[]; loaded: boolean; retry?: () => void } {
  const [options, setOptions] = useState<InstrumentOption[]>([]);
  const [loaded, setLoaded] = useState(false);
  const [failed, setFailed] = useState(false);

  const load = useCallback(() => getBff<{ instruments: InstrumentOption[] }>('/api/bff/profile-options').then((r) => {
    if (r.ok && r.data) { setOptions(r.data.instruments); setLoaded(true); setFailed(false); }
    else setFailed(true);
  }), []);

  useEffect(() => { void load(); }, [load]);

  return { options, loaded, retry: failed ? () => { void load(); } : undefined };
}
