/** 문서를 새로 받아 화면을 연다. 테스트에서 바꿔 끼울 수 있도록 함수로 둔다(jsdom은 이동을 지원하지 않는다). */
export function loadPage(href: string) {
  window.location.replace(href);
}
