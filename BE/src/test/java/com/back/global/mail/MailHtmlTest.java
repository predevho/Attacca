package com.back.global.mail;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MailHtmlTest {

    private static final String SITE = "https://attacca.test";

    @Test
    void 제목에서_서비스_이름을_떼고_문단과_줄바꿈을_살린다() {
        String html = render("[Attacca] 가입 코드", "첫 줄\n둘째 줄\n\n다음 문단");

        assertThat(html).contains(">가입 코드</h1>").contains("첫 줄<br>둘째 줄</p>").contains(">다음 문단</p>");
    }

    @Test
    void 네_칸_들여쓴_줄은_강조한다() {
        assertThat(render("제목", "코드를 입력해 주세요.\n\n    123456\n\n끝")).contains(">123456</div>");
    }

    @Test
    void 사이트_주소만_있는_줄은_링크로_만든다() {
        String html = render("제목", "아래에서 봅니다.\n" + SITE + "/notifications\n");

        assertThat(html).contains("<a href=\"" + SITE + "/notifications\"");
    }

    @Test
    void 회원이_쓴_글은_태그나_링크가_되지_않는다() {
        String html = render("<b>제목</b>",
                "<script>alert(1)</script>\n\n    <img src=x onerror=\"a\">\n\n    https://evil.test\n\nhttps://evil.test\n"
                        + SITE + ".evil.test/login\n" + SITE + "@evil.test\n" + SITE + "/a\"onclick=\"b");

        assertThat(html).doesNotContain("<script", "<img", "<b>", "<a href")
                .contains("&lt;script&gt;", "&lt;img src=x onerror=&quot;a&quot;&gt;");
    }

    private static String render(String subject, String text) {
        return MailHtml.render(new Mail("a@test.com", subject, text), SITE);
    }
}
