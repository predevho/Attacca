export type Author = { id: number; nickname: string; verified: boolean; profileImageUrl?: string | null; /** false면 프로필을 열 수 없다. */ hasProfile?: boolean };

export type AttachmentFile = {
  id: number;
  originalName: string;
  contentType: string;
  size: number;
  url: string;
};

export type Post = {
  id: number;
  author: Author;
  content: string;
  likeCount: number;
  commentCount: number;
  likedByMe: boolean;
  attachments?: AttachmentFile[];
  createdAt: string;
  updatedAt: string;
};

export type Comment = {
  id: number;
  postId: number;
  author: Author;
  content: string;
  likeCount: number;
  likedByMe: boolean;
  createdAt: string;
};

/** `C`는 커서의 모양. 화면은 커서의 내용을 해석하지 않고 다음 쪽을 부를 때 그대로 돌려준다. */
export type CursorPage<T, C = number> = { items: T[]; nextCursor: C | null };

export type Me = { id: number; nickname: string; role: 'USER' | 'ADMIN'; verified: boolean; /** 카카오로만 가입했으면 false. */ hasPassword?: boolean };

/** `postId`는 댓글에만 있다. */
export type Likeable = { id: number; likeCount: number; likedByMe: boolean; postId?: number };
