export type ReportTargetParams = { params: Promise<{ type: string; id: string }> };

/** 신고된 대상 하나의 BE 주소. */
export function reportTargetPath({ type, id }: { type: string; id: string }): string {
  return `/api/v1/admin/reports/targets/${encodeURIComponent(type)}/${encodeURIComponent(id)}`;
}
