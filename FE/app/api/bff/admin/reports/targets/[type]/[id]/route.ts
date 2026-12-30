import { proxyAuthed } from '@/lib/server/bffProxy';
import { reportTargetPath, type ReportTargetParams } from '@/lib/report/targetPath';

export async function GET(_request: Request, { params }: ReportTargetParams) {
  return proxyAuthed(reportTargetPath(await params));
}
