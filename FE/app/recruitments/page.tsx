import { RecruitmentList } from './RecruitmentList';

// 정적으로 만들어 두면 안 된다. Next(16.2.10에서 확인)는 정적 화면이 처음 열린 주소를 그 화면의 공식 주소로 기억해,
// `/recruitments?scope=closed`로 들어온 사람이 `/recruitments` 링크를 눌러도 조건이 풀리지 않는다.
export const dynamic = 'force-dynamic';

export default function RecruitmentsPage() {
  return <RecruitmentList />;
}
