package com.back.global.mail;

import java.util.regex.Pattern;
import org.springframework.web.util.HtmlUtils;

/**
 * 글자 메일을 같은 내용의 HTML로 바꾼다. 문구는 {@link Mail#text()} 하나만 쓰고 두 벌로 관리하지 않는다.
 *
 * <ul>
 *   <li>빈 줄은 문단을 나눈다.
 *   <li>네 칸 들여쓴 줄은 강조한다. 인증 코드와 글 제목이 여기에 온다.
 *   <li>우리 사이트 주소만 있는 줄은 링크로 만든다. 회원이 쓴 글에 든 다른 주소는 링크로 만들지 않는다.
 * </ul>
 *
 * <p>메일 앱은 {@code <style>}과 바깥 이미지를 막는 일이 많아 태그마다 모양을 적고 이미지를 쓰지 않는다.
 */
final class MailHtml {

    private static final String SUBJECT_PREFIX = "[Attacca] ";
    private static final String EMPHASIS_INDENT = "    ";
    /** 사이트 주소 뒤에 올 수 있는 경로. {@code 사이트.evil.com}이나 {@code 사이트@evil.com}은 맞지 않는다. */
    private static final Pattern PATH = Pattern.compile("(/[A-Za-z0-9/_-]*)?");

    private static final String PARAGRAPH = "<p style=\"margin:0 0 16px;font-size:16px;line-height:1.6;color:#191f28\">";
    private static final String EMPHASIS = "<div style=\"margin:0 0 16px;padding:16px;border-radius:8px;"
            + "background:#f3f5f7;font-size:22px;font-weight:700;line-height:1.4;color:#191f28;word-break:break-word\">";
    private static final String LINK_STYLE = "color:#2f5480;word-break:break-all";

    private static final String PAGE = """
            <!doctype html>
            <html lang="ko">
            <head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"></head>
            <body style="margin:0;padding:24px 12px;background:#f3f5f7;\
            font-family:-apple-system,'Apple SD Gothic Neo','Malgun Gothic',sans-serif">
            <div style="max-width:480px;margin:0 auto;padding:32px 24px;border-radius:12px;background:#ffffff">
            <div style="margin:0 0 24px;font-size:18px;font-weight:700;color:#2f5480">Attacca</div>
            <h1 style="margin:0 0 16px;font-size:20px;line-height:1.4;color:#191f28">{title}</h1>
            {body}</div>
            </body>
            </html>
            """;

    private MailHtml() {
    }

    static String render(Mail mail, String siteUrl) {
        String title = mail.subject().startsWith(SUBJECT_PREFIX)
                ? mail.subject().substring(SUBJECT_PREFIX.length()) : mail.subject();
        // 제목이나 본문에 {title}, {body}라는 글자가 있어도 바뀌지 않게, 치환하지 않고 나눠서 이어 붙인다.
        String[] aroundTitle = PAGE.split("\\{title}");
        String[] aroundBody = aroundTitle[1].split("\\{body}");
        return aroundTitle[0] + HtmlUtils.htmlEscape(title, "UTF-8") + aroundBody[0]
                + body(mail.text(), siteUrl) + aroundBody[1];
    }

    private static String body(String text, String siteUrl) {
        StringBuilder html = new StringBuilder();
        StringBuilder paragraph = new StringBuilder();
        for (String line : text.lines().toList()) {
            if (line.isBlank()) {
                closeParagraph(html, paragraph);
            } else if (line.startsWith(EMPHASIS_INDENT)) {
                closeParagraph(html, paragraph);
                html.append(EMPHASIS).append(HtmlUtils.htmlEscape(line.strip(), "UTF-8")).append("</div>\n");
            } else {
                paragraph.append(paragraph.isEmpty() ? "" : "<br>").append(inline(line, siteUrl));
            }
        }
        closeParagraph(html, paragraph);
        return html.toString();
    }

    private static void closeParagraph(StringBuilder html, StringBuilder paragraph) {
        if (!paragraph.isEmpty()) {
            html.append(PARAGRAPH).append(paragraph).append("</p>\n");
            paragraph.setLength(0);
        }
    }

    private static String inline(String line, String siteUrl) {
        String escaped = HtmlUtils.htmlEscape(line, "UTF-8");
        boolean ourAddress = line.startsWith(siteUrl) && PATH.matcher(line.substring(siteUrl.length())).matches();
        return ourAddress
                ? "<a href=\"" + escaped + "\" style=\"" + LINK_STYLE + "\">" + escaped + "</a>" : escaped;
    }
}
