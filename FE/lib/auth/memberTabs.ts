const KEY = 'attacca:member';

/** 지금 로그인한 회원 번호를 다른 탭에 알린다. 로그아웃했으면 null. 저장소를 못 쓰면 알리지 않고 넘어간다. */
export function announceMember(id: number | null) {
  try {
    if (id === null) localStorage.removeItem(KEY);
    else localStorage.setItem(KEY, String(id));
  } catch { /* 저장소가 막힌 브라우저에서도 화면은 그대로 쓸 수 있다 */ }
}

/** 마지막으로 알려진 회원 번호. 모르면 null. */
export function announcedMember(): number | null {
  try {
    const id = localStorage.getItem(KEY);
    return id === null ? null : Number(id);
  } catch {
    return null;
  }
}

/** 다른 탭에서 로그인한 회원이 바뀌면 알려 준다. 돌려준 함수를 부르면 멈춘다. */
export function onMemberChange(listener: (id: number | null) => void): () => void {
  const onStorage = (event: StorageEvent) => {
    // key가 null이면 저장소를 통째로 비운 것이다.
    if (event.key === KEY || event.key === null) listener(event.newValue === null ? null : Number(event.newValue));
  };
  window.addEventListener('storage', onStorage);
  return () => window.removeEventListener('storage', onStorage);
}
