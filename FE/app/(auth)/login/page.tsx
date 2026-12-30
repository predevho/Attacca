import { LoginForm } from './LoginForm';

/** OAuth/로그인 실패 코드 → 사용자 안내 문구. */
export const ERROR_MESSAGES: Record<string, string> = {
  state: '보안 검증에 실패했습니다. 다시 시도해 주세요.',
  kakao_cancelled: '카카오 로그인이 취소되었습니다.',
  oauth: '카카오 로그인에 실패했습니다.',
  oauth_link: '같은 이메일로 가입한 계정이 있습니다. 가입할 때 쓴 방법으로 로그인해 주세요.',
  oauth_link_expired: '연결할 시간이 지났습니다. 카카오 로그인을 다시 눌러 주세요.',
  withdrawal_expired: '탈퇴를 취소할 시간이 지났습니다. 다시 로그인해 주세요.',
  withdrawal_closed: '탈퇴를 취소할 수 있는 기간이 지나 계정을 정리하고 있습니다. 한 시간쯤 뒤에 다시 가입할 수 있습니다.',
  oauth_config: '카카오 로그인이 현재 설정되지 않았습니다.',
};

export default async function LoginPage({
  searchParams,
}: {
  searchParams: Promise<{ error?: string; next?: string; joined?: string; reset?: string; withdrawn?: string }>;
}) {
  const { error, next, joined, reset, withdrawn } = await searchParams;
  const initialError = error ? (ERROR_MESSAGES[error] ?? '로그인에 실패했습니다.') : null;
  // next는 미들웨어가 붙인 원래 목적지다. 안전성 검사는 LoginForm이 safeNext로 한다.
  return <LoginForm initialError={initialError} next={next ?? null} joined={joined === '1'} reset={reset === '1'} withdrawn={withdrawn === '1'} />;
}
