import { describe, it, expect } from 'vitest';
import { NAV_ITEMS, isActive, shouldShowHeader, shouldShowTabBar } from '@/lib/layout/header';

describe('shouldShowHeader', () => {
  it('로그인 화면에는 최소 헤더를 보여주고 회원가입 화면은 숨긴다', () => {
    expect(shouldShowHeader('/login')).toBe(true);
    expect(shouldShowHeader('/signup')).toBe(false);
  });

  it('그 외 화면에서는 헤더를 보여준다', () => {
    expect(shouldShowHeader('/feed')).toBe(true);
    expect(shouldShowHeader('/feed/12')).toBe(true);
    expect(shouldShowHeader('/')).toBe(true);
  });

  it('경로 접두가 우연히 겹치는 것은 인증 화면으로 보지 않는다', () => {
    expect(shouldShowHeader('/loginsomething')).toBe(true);
  });
});

describe('isActive', () => {
  it('정확히 일치하면 활성이다', () => {
    expect(isActive('/feed', '/feed')).toBe(true);
  });

  it('하위 경로도 활성으로 본다', () => {
    expect(isActive('/feed/12', '/feed')).toBe(true);
    expect(isActive('/recruitments/3/edit', '/recruitments')).toBe(true);
  });

  it('다른 경로는 활성이 아니다', () => {
    expect(isActive('/performances', '/feed')).toBe(false);
  });
});

describe('NAV_ITEMS', () => {
  it('홈과 도메인 화면 4개를 담는다', () => {
    expect(NAV_ITEMS.map((i) => i.href))
      .toEqual(['/', '/feed', '/performances', '/recruitments', '/chat']);
  });
});

describe('홈(/) 활성 판정', () => {
  it('홈에서만 활성이다', () => {
    expect(isActive('/', '/')).toBe(true);
  });

  it('다른 경로가 홈을 활성으로 만들지 않는다', () => {
    // '/'는 모든 경로의 접두사처럼 보이므로 여기서 새면 항상 홈이 활성이 된다.
    expect(isActive('/feed', '/')).toBe(false);
    expect(isActive('/performances/12', '/')).toBe(false);
  });
});

describe('shouldShowTabBar', () => {
  it('일반 화면과 채팅 목록에서는 보인다', () => {
    expect(['/', '/feed/12', '/recruitments', '/chat', '/chat/new', '/login'].every(shouldShowTabBar)).toBe(true);
  });

  it('입력창이 바닥에 붙는 채팅방과 가입 화면에서는 감춘다', () => {
    expect(shouldShowTabBar('/chat/3')).toBe(false);
    expect(shouldShowTabBar('/signup')).toBe(false);
  });
});
