import { proxyAuthed } from '@/lib/server/bffProxy';
import { reportTargetPath, type ReportTargetParams } from '@/lib/report/targetPath';

export async function POST(request: Request, { params }: ReportTargetParams) {
  return proxyAuthed(`${reportTargetPath(await params)}/decisions`, { method: 'POST', body: await request.text() });
}
