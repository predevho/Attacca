import { ACCOUNT_HEADER } from '@/lib/auth/accountHeader';
import { withLoginLock } from '@/lib/auth/loginLock';

/** `status`는 HTTP 상태 코드. 서버에 닿지도 못했으면 없다. 로그인이 끝난 것(401)과 서버 오류를 구분할 때 쓴다. */
export type BffResult<T = unknown> = { ok: boolean; status?: number; data?: T; message: string | null };

/** 서버가 `reissueAs`를 붙이면 토큰을 다시 받고 재시도할 수 있다. 값은 요청을 보낸 회원 번호다. */
type RawResult<T> = BffResult<T> & { reissueAs?: string };

/** 로그인 쿠키를 바꾸는 주소. 다른 탭과 겹치지 않게 차례로 보낸다. */
const CHANGES_LOGIN = new Set([
  '/api/bff/login', '/api/bff/logout', '/api/bff/session', '/api/bff/oauth/kakao/complete', '/api/bff/oauth/link',
  '/api/bff/members/me', '/api/bff/members/me/password', '/api/bff/me/sessions',
  '/api/bff/members/me/withdrawal', '/api/bff/withdrawal/cancel',
]);
/** 차례를 쥔 요청이 응답 없이 멈추면 다른 탭도 함께 멈춘다. */
const LOGIN_CHANGE_TIMEOUT_MS = 20_000;

async function parse<T>(res: Response): Promise<RawResult<T>> {
  try {
    return { ...((await res.json()) as RawResult<T>), status: res.status };
  } catch {
    return { ok: false, status: res.status, message: '응답을 해석할 수 없습니다.' };
  }
}

/**
 * fetch 자체가 reject하는 경우(오프라인, DNS 실패 등)까지 결과값으로 흡수한다.
 * 이게 없으면 호출부의 `.then(...)`이 unhandled rejection이 되고 화면이 로딩 상태로 영구히 멈춘다.
 * 모든 호출부가 이미 `ok === false`를 다루므로 반환 모양은 그대로다.
 */
async function fetchBff<T>(path: string, init: RequestInit): Promise<RawResult<T>> {
  let res: Response;
  try {
    res = await fetch(path, init);
  } catch {
    return { ok: false, message: '서버에 연결할 수 없습니다.' };
  }
  return parse<T>(res);
}

function send<T>(path: string, init: RequestInit): Promise<RawResult<T>> {
  if (init.method === 'GET' || !CHANGES_LOGIN.has(path)) return fetchBff<T>(path, init);
  // 응답을 기다리다 화면을 옮겨도 끝까지 받는다(keepalive). 취소되면 새 refresh를 잃어 나중에 로그아웃된다.
  return withLoginLock(() => fetchBff<T>(path, {
    ...init, keepalive: true, signal: AbortSignal.timeout(LOGIN_CHANGE_TIMEOUT_MS),
  }));
}

type Reissued = RawResult<{ account: string }>;
let reissuing: Promise<Reissued> | null = null;
/** 마지막으로 성공한 재발급과 그 시각. */
let lastReissued: { result: Reissued; at: number } | null = null;

/**
 * 한 화면의 여러 요청이 함께 401을 받아도 재발급은 한 번만 한다.
 * 재발급이 끝나기 전에 보낸 요청이라면 옛 토큰으로 401을 받은 것이므로 그 결과를 그대로 쓴다.
 */
async function reissue(sentAt: number): Promise<Reissued> {
  if (lastReissued && lastReissued.at >= sentAt) return lastReissued.result;
  reissuing ??= send<{ account: string }>('/api/bff/session', { method: 'POST' })
    .then((result) => {
      lastReissued = result.ok ? { result, at: performance.now() } : null;
      return result;
    })
    .finally(() => { reissuing = null; });
  return reissuing;
}

const ACCOUNT_CHANGED = { ok: false, status: 409, message: '다른 계정으로 로그인했습니다. 화면을 새로고침해 주세요.' };

/** 보내고, 로그인은 살아 있는데 access만 끝났으면 다시 받아 한 번만 재시도한다. */
async function request<T>(path: string, init: RequestInit): Promise<BffResult<T>> {
  const sentAt = performance.now();
  const { reissueAs, ...first } = await send<T>(path, init);
  if (reissueAs === undefined) return first;
  const sentBy = (init.headers as Record<string, string> | undefined)?.[ACCOUNT_HEADER];
  if (sentBy !== undefined && sentBy !== reissueAs) return ACCOUNT_CHANGED;

  const reissued = await reissue(sentAt);
  if (!reissued.ok) return { ok: false, status: reissued.status, message: reissued.message };
  if (reissued.data?.account !== reissueAs) {
    // 기다리는 사이 다른 탭에서 계정을 바꿨다. 다시 보내면 앞 회원이 쓴 것이 새 회원의 이름으로 올라간다.
    return ACCOUNT_CHANGED;
  }
  // 이 순간에도 다른 탭이 로그인할 수 있다. 실제로 쓰일 쿠키의 회원이 같은지는 서버가 마지막으로 본다.
  const { reissueAs: _again, ...second } = await send<T>(path, {
    ...init, headers: { ...(init.headers as Record<string, string> | undefined), [ACCOUNT_HEADER]: reissueAs },
  });
  return second;
}

function accountHeader(account?: number): Record<string, string> {
  return account === undefined ? {} : { [ACCOUNT_HEADER]: String(account) };
}

/** 클라이언트 컴포넌트 전용: same-origin BFF만 호출한다. 토큰은 서버 쿠키에 있으므로 여기서 다루지 않는다.
 * `account`를 주면 지금 로그인한 회원이 그 회원일 때만 처리한다.
 * `signal`로 취소하면 토큰을 다시 받은 뒤의 재시도도 하지 않는다. */
export async function postBff<T = unknown>(path: string, body?: unknown, account?: number, signal?: AbortSignal): Promise<BffResult<T>> {
  return request<T>(path, {
    method: 'POST',
    signal,
    headers: { 'content-type': 'application/json', ...accountHeader(account) },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
}

export async function getBff<T = unknown>(path: string, account?: number, signal?: AbortSignal): Promise<BffResult<T>> {
  return request<T>(path, { method: 'GET', signal, headers: accountHeader(account) });
}

/**
 * 화면이 스스로 되풀이하는 확인에 쓴다. access가 끝났어도 다시 받지 않고 null을 준다.
 * 다시 받으면 아무도 쓰지 않고 켜 둔 화면이 로그인 기한을 계속 늘린다. 사용자가 움직이면 다른 요청이 다시 받는다.
 */
export async function peekBff<T = unknown>(path: string, account: number): Promise<BffResult<T> | null> {
  const { reissueAs, ...result } = await send<T>(path, { method: 'GET', headers: accountHeader(account) });
  if (reissueAs === undefined) return result;
  return reissueAs === String(account) ? null : ACCOUNT_CHANGED;
}

export async function putBff<T = unknown>(path: string, body?: unknown, account?: number): Promise<BffResult<T>> {
  return request<T>(path, {
    method: 'PUT',
    headers: { 'content-type': 'application/json', ...accountHeader(account) },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
}

export async function patchBff<T = unknown>(path: string, body?: unknown, account?: number): Promise<BffResult<T>> {
  return request<T>(path, {
    method: 'PATCH',
    headers: { 'content-type': 'application/json', ...accountHeader(account) },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
}

export async function deleteBff<T = unknown>(path: string, account?: number): Promise<BffResult<T>> {
  return request<T>(path, { method: 'DELETE', headers: accountHeader(account) });
}
