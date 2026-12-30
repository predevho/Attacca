import { Button } from '@/components/ui/Button';
import { StatusMessage } from '@/components/ui/StatusMessage';
import { reloadPage } from '@/lib/reloadPage';

/** 화면에 필요한 정보를 불러오지 못했을 때의 안내. 여러 요청이 함께 실패했을 수 있어 따로 정하지 않으면 화면 전체를 다시 불러온다. */
export function LoadFailed({
  message = '정보를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.',
  onRetry = reloadPage,
}: { message?: string; onRetry?: () => void }) {
  return (
    <div className="mb-4 flex flex-col items-start gap-3">
      <StatusMessage tone="danger">{message}</StatusMessage>
      <Button variant="secondary" type="button" onClick={onRetry} className="min-h-11">다시 시도</Button>
    </div>
  );
}
