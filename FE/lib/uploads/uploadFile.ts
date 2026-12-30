import { postBff, type BffResult } from '@/lib/api';

export const MAX_FILE_SIZE_BYTES = 10 * 1024 * 1024;
export const IMAGE_ACCEPT = '.jpg,.jpeg,.png,.webp,image/jpeg,image/png,image/webp';
/** 느린 회선에서도 10MB를 올릴 만큼 기다리되, 멈춘 연결을 끝없이 기다리지는 않는다. */
const UPLOAD_TIMEOUT_MS = 5 * 60_000;

const TYPE_BY_EXTENSION: Record<string, string> = {
  jpg: 'image/jpeg', jpeg: 'image/jpeg', jfif: 'image/jpeg', png: 'image/png', webp: 'image/webp', pdf: 'application/pdf',
};

/** 올릴 수 있는 파일의 형식. 이름과 브라우저가 알려 준 형식이 다르거나 받지 않는 파일이면 null. */
export function uploadableType(file: File): string | null {
  const extension = file.name.slice(file.name.lastIndexOf('.') + 1).toLowerCase();
  const type = file.name.includes('.') && Object.hasOwn(TYPE_BY_EXTENSION, extension) ? TYPE_BY_EXTENSION[extension] : null;
  return type && (file.type === '' || file.type === type) ? type : null;
}

/** 프로필 사진과 포스터로 쓸 수 없는 이유. 쓸 수 있으면 null. */
export function imageProblem(file: File): string | null {
  if (!uploadableType(file)?.startsWith('image/')) return 'JPG, PNG, WebP 이미지만 올릴 수 있습니다.';
  if (file.size === 0) return '빈 파일입니다. 다른 이미지를 골라 주세요.';
  return file.size > MAX_FILE_SIZE_BYTES ? '이미지는 10MB까지 올릴 수 있습니다.' : null;
}

type StartedUpload = { uploadId: number; url: string; headers: Record<string, string> };

/**
 * 파일 하나를 저장소에 직접 올리고 그 번호를 돌려준다. 글이나 프로필에 붙이는 요청에 이 번호를 쓴다.
 * 실패하면 처음부터 다시 부르면 된다. 올리다 만 파일은 서버가 하루 뒤에 지운다.
 *
 * @param account 화면을 연 회원. 올리는 사이 다른 탭에서 계정을 바꾸면 서버가 거절한다.
 */
export async function uploadFile(file: File, account: number): Promise<BffResult<number>> {
  const started = await postBff<StartedUpload>('/api/bff/uploads',
    { name: file.name, contentType: uploadableType(file) ?? file.type, size: file.size }, account);
  if (!started.ok || !started.data) return { ...started, ok: false, data: undefined };
  const { uploadId, url, headers } = started.data;

  try {
    // 저장소는 우리 서버가 아니다. 로그인 쿠키를 보내지 않는다.
    await fetch(url, { method: 'PUT', headers, body: file, credentials: 'omit', signal: AbortSignal.timeout(UPLOAD_TIMEOUT_MS) });
  } catch {
    // 다 올라갔는데 답만 못 받았을 수 있다. 실제로 올라왔는지는 서버가 확인한다.
  }

  const complete = () => postBff(`/api/bff/uploads/${uploadId}/complete`, undefined, account);
  let completed = await complete();
  // 여러 번 물어도 결과가 같다. 답을 못 받았거나 서버가 잠깐 실패했으면 한 번 더 묻는다.
  if (!completed.ok && (completed.status ?? 500) >= 500) completed = await complete();
  return completed.ok
    ? { ok: true, status: completed.status, data: uploadId, message: null }
    : { ok: false, status: completed.status, message: completed.message };
}
