import { PerformanceList } from './PerformanceList';

// 주소의 조건을 읽는 화면은 정적으로 만들면 안 된다. 이유는 app/recruitments/page.tsx에 적었다.
export const dynamic = 'force-dynamic';

export default function PerformancesPage() {
  return <PerformanceList />;
}
