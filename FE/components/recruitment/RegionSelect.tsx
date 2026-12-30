import { topRegionOf } from '@/lib/recruitment/conditions';
import type { PostingRegion, RegionOption } from '@/lib/recruitment/types';

type RegionSelectProps = {
  regions: RegionOption[];
  /** 고른 지역의 코드. 고르지 않았으면 ''. 시·도 전체를 고르면 시·도의 코드다. */
  value: string;
  onChange: (code: string) => void;
  /** 고르지 않았을 때 보일 글자. 예: "전체 지역" */
  emptyLabel: string;
  /** 목록에 없는 지금 값의 이름. 폐지된 지역으로 올린 공고를 고칠 때 쓴다. */
  current?: PostingRegion | null;
  /** 첫 칸에 붙일 속성(id, 오류 연결 등). */
  firstProps?: React.ComponentProps<'select'>;
  className: string;
};

/** 시·도를 고르면 시·군·구 칸이 이어서 나온다. 시·군·구를 고르지 않으면 시·도 전체다. */
export function RegionSelect({ regions, value, onChange, emptyLabel, current, firstProps, className }: RegionSelectProps) {
  const top = topRegionOf(value, regions);
  return (
    <>
      <select aria-label="지역" {...firstProps} value={top?.code ?? value} onChange={(e) => onChange(e.target.value)} className={className}>
        <option value="">{emptyLabel}</option>
        {value && !top && <option value={value}>{current?.code === value ? current.name : value}</option>}
        {regions.map((r) => <option key={r.code} value={r.code}>{r.name}</option>)}
      </select>
      {top && top.children.length > 0 && (
        <select aria-label="시·군·구" disabled={firstProps?.disabled} value={value} onChange={(e) => onChange(e.target.value)} className={className}>
          <option value={top.code}>{top.name} 전체</option>
          {top.children.map((c) => <option key={c.code} value={c.code}>{c.name}</option>)}
        </select>
      )}
    </>
  );
}
