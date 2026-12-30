/** 차단하면 무엇이 달라지는지 알리고 확인받는다. */
export function confirmBlock(nickname: string): boolean {
  return window.confirm(`${nickname} 님을 차단하시겠습니까?\n\n서로의 팔로우가 끊기고, 차단을 풀 때까지 서로 팔로우하거나 1:1 메시지를 보낼 수 없습니다. 함께 있는 단체방에는 그대로 남습니다. 상대에게는 알리지 않습니다.`);
}
