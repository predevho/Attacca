/**
 * 회원가입 입력 검증 — 화면에서 즉시 알려 주기 위한 것.
 *
 * ⚠️ **이건 방어가 아니다.** 실제 방어는 서버가 한다(`@Valid`, DOMAIN-MEMBER-STATUTE §3.3).
 * 화면을 거치지 않는 요청은 언제나 가능하므로, 여기 규칙을 느슨하게 두더라도
 * 서버가 막는다. 반대로 여기가 서버보다 엄격하면 **서버가 받아 주는 값을 화면이
 * 거부**하게 되므로, 규칙은 서버와 같게 유지한다.
 *
 * 서버 쪽 규칙: `BE/.../dto/SignupRequest.java`
 */

export type SignupForm = {
  loginId: string;
  password: string;
  passwordConfirm: string;
  nickname: string;
  agreedTerms: boolean;
  agreedPrivacy: boolean;
};

export type Consents = Pick<SignupForm, 'agreedTerms' | 'agreedPrivacy'>;

export type SignupErrors = Partial<Record<keyof SignupForm, string>>;

const LOGIN_ID = /^[a-z0-9_]{8,20}$/;
// 서버는 @Email 을 쓴다. 여기서는 흔한 실수(@ 없음, 도메인 없음)만 잡는다 —
// 이메일 형식을 정규식으로 완벽히 맞추려는 시도는 늘 실패한다.
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** 이메일이 틀렸으면 이유를 알려 준다. */
export function emailError(email: string): string | undefined {
  if (!email) return '이메일을 입력해 주세요.';
  if (!EMAIL.test(email)) return '이메일 형식이 올바르지 않습니다.';
  return email.length > 254 ? '이메일이 너무 깁니다.' : undefined;
}

/** 가입과 비밀번호 재설정이 함께 쓰는 새 비밀번호 규칙. */
export function newPasswordErrors(form: Pick<SignupForm, 'password' | 'passwordConfirm'>): Pick<SignupErrors, 'password' | 'passwordConfirm'> {
  const e: Pick<SignupErrors, 'password' | 'passwordConfirm'> = {};

  if (!form.password) e.password = '비밀번호를 입력해 주세요.';
  else if (form.password.length < 8 || form.password.length > 20) e.password = '8자 이상 20자 이하로 입력해 주세요.';
  else if (/\s/.test(form.password)) e.password = '공백은 쓸 수 없습니다.';

  // 확인란은 서버로 보내지 않는다. 오타로 잘못된 비밀번호가 저장되는 것만 막는다.
  if (!form.passwordConfirm) e.passwordConfirm = '비밀번호를 한 번 더 입력해 주세요.';
  else if (form.password !== form.passwordConfirm) e.passwordConfirm = '비밀번호가 일치하지 않습니다.';

  return e;
}

/** 오류는 화면에 놓인 칸 순서대로 담는다. 첫 번째 칸으로 초점을 옮길 때 이 순서를 쓴다. */
export function validateSignup(form: SignupForm): SignupErrors {
  const e: SignupErrors = {};

  if (!form.loginId) e.loginId = '아이디를 입력해 주세요.';
  else if (!LOGIN_ID.test(form.loginId)) e.loginId = '영문 소문자·숫자·밑줄 8~20자로 입력해 주세요.';

  return { ...e, ...newPasswordErrors(form), ...validateOnboarding(form) };
}

/** 가입과 닉네임 변경이 함께 쓰는 규칙. */
export function validateNickname(value: string): string | undefined {
  const { length } = value.trim();
  if (length === 0) return '닉네임을 입력해 주세요.';
  return length < 2 || length > 20 ? '2자 이상 20자 이하로 입력해 주세요.' : undefined;
}

/** 카카오로 처음 온 회원도 함께 쓰는 규칙. 닉네임과 필수 동의. */
export function validateOnboarding(form: Pick<SignupForm, 'nickname'> & Consents): Pick<SignupErrors, 'nickname' | keyof Consents> {
  const e: Pick<SignupErrors, 'nickname' | keyof Consents> = {};

  const nickname = validateNickname(form.nickname);
  if (nickname) e.nickname = nickname;

  // 둘 다 필수다. 선택 동의는 두지 않는다 — 보내는 것이 없으므로 받을 이유가 없다.
  if (!form.agreedTerms) e.agreedTerms = '이용약관에 동의해 주세요.';
  if (!form.agreedPrivacy) e.agreedPrivacy = '개인정보 수집·이용에 동의해 주세요.';

  return e;
}

export function hasError(errors: SignupErrors): boolean {
  return Object.keys(errors).length > 0;
}
