const LOCK = 'attacca:login';

/**
 * 로그인 쿠키를 바꾸는 일을 모든 탭에서 한 번에 하나씩 한다. 응답이 쿠키를 심을 때까지 다음 일이 기다린다.
 * 겹치면 늦게 온 재발급 응답이 새로 로그인한 쿠키를 지우거나 덮어쓴다.
 *
 * Web Locks를 못 쓰는 환경(https가 아닌 주소 등)에서는 그냥 실행한다.
 */
export function withLoginLock<T>(run: () => Promise<T>): Promise<T> {
  return globalThis.navigator?.locks ? navigator.locks.request(LOCK, run) as Promise<T> : run();
}
