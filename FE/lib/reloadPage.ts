/** 화면 전체를 다시 불러온다. 테스트에서 바꿔 끼울 수 있도록 함수로 둔다(jsdom은 reload를 지원하지 않는다). */
export function reloadPage() {
  window.location.reload();
}
