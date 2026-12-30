import type { AttachmentFile, Author } from '@/lib/feed/types';

export type RecruitmentScope = 'OPEN' | 'CLOSED' | 'ALL';
export type RecruitmentStatus = 'OPEN' | 'CLOSED';
export type ApplicationStatus = 'PENDING' | 'ACCEPTED' | 'REJECTED' | 'WITHDRAWN' | 'CANCELED';
/** 수락된 지원을 취소한 쪽. */
export type CancelParty = 'APPLICANT' | 'AUTHOR';

export type PayType = 'PAID' | 'UNPAID' | 'NEGOTIABLE';

/** 이름은 상위 지역까지 붙어 있다. 예: "서울특별시 서초구" */
export type PostingRegion = { code: string; name: string };
/** 고를 수 있는 지역. 시·도의 children은 시·군·구다. */
export type RegionOption = { code: string; name: string; children: RegionOption[] };

/** 공고가 모집하는 악기 하나. */
export type PostingPart = {
  instrument: string; // 악기 enum명
  headcount: number | null; // null=인원 미정
  accepted: number;
  applied: number; // 대기 중 + 수락됨
  full: boolean;
};

export type Posting = {
  id: number;
  author: Author;
  title: string;
  description: string | null;
  parts: PostingPart[];
  full: boolean; // 모든 파트의 인원이 찼다
  /** 지역과 보수 구분은 고르게 하기 전의 공고면 null이다. */
  region: PostingRegion | null;
  location: string | null; // 자세한 위치
  payType: PayType | null;
  fee: string | null; // 금액과 조건
  deadline: string | null; // null=상시모집
  status: RecruitmentStatus;
  closed: boolean; // BE 파생 마감판정
  attachments?: AttachmentFile[];
  createdAt: string;
  updatedAt: string;
};

/** 비회원에게도 보이는 공고. 작성자의 회원 번호는 회원이 상세를 읽었을 때만 있다. */
export type PublicPosting = Omit<Posting, 'author' | 'status'> & { author: Pick<Author, 'nickname' | 'verified'> & Partial<Author> };

/** 모집 인원은 입력한 글자 그대로 둔다. '' = 미정 */
export type PartFormValue = { instrument: string; headcount: string };

/** 등록/수정 폼 값(모두 문자열/배열). toPostingRequest로 BE 요청으로 변환. */
export type PostingFormValues = {
  title: string;
  description: string;
  parts: PartFormValue[];
  region: string; // 지역 코드, '' = 아직 고르지 않음
  location: string;
  payType: PayType | '';
  fee: string;
  deadline: string; // datetime-local, '' = 상시모집
};

export type Cancellation = { by: CancelParty; reason: string; canceledAt: string };

/** 지원자가 보는 공고. HIDDEN은 지금 볼 수 없고, ABANDONED는 작성자가 탈퇴해 처리할 사람이 없다. */
export type PostingState = 'VISIBLE' | 'HIDDEN' | 'ABANDONED' | 'DELETED';

export type Application = {
  id: number;
  /** 어느 공고에 지원했는지. 삭제된 공고를 가리키면 null 이다. */
  postingTitle: string | null;
  postingState: PostingState;
  postingId: number;
  applicant: Author;
  instrument: string;
  message: string;
  status: ApplicationStatus;
  /** 수락된 뒤 취소됐을 때만 있다. */
  cancellation: Cancellation | null;
  createdAt: string;
  updatedAt: string;
};

export type InstrumentOption = { code: string; label: string };
