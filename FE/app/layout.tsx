import type { Metadata, Viewport } from "next";
// 글자 묶음별로 나뉜 가변 글꼴. 화면에 쓰인 글자가 든 조각만 내려받는다(OFL, public/licenses).
import "pretendard/dist/web/variable/pretendardvariable-dynamic-subset.css";
import "./globals.css";
import { Header } from "@/components/layout/Header";
import { TabBar } from "@/components/layout/TabBar";
import { ThemeProvider } from "@/components/theme/ThemeProvider";

export const metadata: Metadata = {
  title: "Attacca",
  description: "음악인 커뮤니티 — 연주회 소개, 구인, 연주자들의 소통",
};

// 하단 탭이 아이폰 홈 막대와 겹치지 않도록 안전 영역(env(safe-area-inset-*))을 쓴다.
export const viewport: Viewport = { viewportFit: "cover" };

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html
      lang="ko"
      className="h-full antialiased"
    >
      <body className="min-h-full flex flex-col bg-paper text-ink">
        <ThemeProvider>
          <Header />
          {children}
          <TabBar />
        </ThemeProvider>
      </body>
    </html>
  );
}
