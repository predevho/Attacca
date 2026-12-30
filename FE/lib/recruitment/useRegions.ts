'use client';

import { useCallback, useEffect, useState } from 'react';
import { getBff } from '@/lib/api';
import type { RegionOption } from '@/lib/recruitment/types';

/** 고를 수 있는 지역. 불러오지 못했을 때만 `retry`가 있다. */
export function useRegions(): { regions: RegionOption[]; retry?: () => void } {
  const [regions, setRegions] = useState<RegionOption[]>([]);
  const [failed, setFailed] = useState(false);

  const load = useCallback(() => getBff<RegionOption[]>('/api/bff/public/recruitments/regions').then((r) => {
    if (r.ok && r.data) setRegions(r.data);
    setFailed(!r.ok);
  }), []);

  useEffect(() => { void load(); }, [load]);

  return { regions, retry: failed ? () => { void load(); } : undefined };
}
