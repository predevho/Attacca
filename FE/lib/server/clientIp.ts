import 'server-only';

/**
 * 요청한 사람의 IP를 BE에 알린다. 넘기지 않으면 BE에는 이 서버의 IP만 보여, 모두가 메일 발송 한도 하나를 나눠 쓴다.
 * BE는 비밀값이 맞을 때만 이 IP를 믿는다. 아무나 헤더를 꾸며 한도를 피하지 못하게 한다.
 */
export function clientIpHeaders(request: Request): Record<string, string> {
  const secret = process.env.BFF_SECRET;
  // Vercel이 직접 채우는 값이다. 브라우저가 같은 이름으로 보내도 Vercel이 덮어쓴다.
  const ip = request.headers.get('x-vercel-forwarded-for')?.split(',')[0].trim();
  return secret && ip ? { 'x-attacca-client-ip': ip, 'x-attacca-bff-secret': secret } : {};
}
