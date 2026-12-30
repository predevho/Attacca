const EXCERPT_LENGTH = 60;

/** 링크 이름에 쓸 앞부분. 긴 글을 통째로 읽지 않게 한다. */
export function excerpt(content: string): string {
  const letters = [...content.replace(/\s+/g, ' ').trim()];
  return letters.length > EXCERPT_LENGTH ? `${letters.slice(0, EXCERPT_LENGTH).join('')}…` : letters.join('');
}
