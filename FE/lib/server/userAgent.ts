import 'server-only';

/** 로그인하는 브라우저를 BE에 알린다. 넘기지 않으면 기기 목록에 브라우저가 아니라 이 서버가 남는다. */
export function userAgentHeader(request: Request): Record<string, string> {
  const userAgent = request.headers.get('user-agent');
  return userAgent ? { 'user-agent': userAgent } : {};
}
