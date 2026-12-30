import { isHttpUrl } from '@/lib/url';

/** 신청에 붙은 링크들. http(s)가 아닌 주소는 누를 수 없게 글자로만 보여 준다. */
export function ExternalLinks({ urls }: { urls: string[] }) {
  return (
    <ul>
      {urls.map((url, index) => (
        <li key={index} className="wrap-anywhere">
          {isHttpUrl(url)
            ? <a href={url} target="_blank" rel="noreferrer" aria-label={`활동 링크 ${index + 1} (새 창): ${url}`}
                className="inline-flex min-h-11 items-center text-brand underline underline-offset-4">{url}</a>
            : url}
        </li>
      ))}
    </ul>
  );
}
