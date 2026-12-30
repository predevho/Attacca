'use client';

import { useRef } from 'react';
import Link from 'next/link';
import { AuthorBadge } from '@/components/feed/AuthorBadge';
import { LikeButton } from '@/components/feed/LikeButton';
import { PhotoGrid } from '@/components/feed/PhotoGrid';
import { Avatar } from '@/components/ui/Avatar';
import { MemberLink } from '@/components/ui/MemberLink';
import { RelativeTime } from '@/components/ui/RelativeTime';
import { splitAttachments } from '@/lib/attachments/split';
import type { Post } from '@/lib/feed/types';
import { excerpt } from '@/lib/text';
import { useClamped } from '@/lib/useClamped';

/** 긴 글을 통째로 링크 이름으로 읽지 않게 앞부분만 쓴다. */
function linkLabel(post: Post, photos: number, files: number): string {
  return [`${post.author.nickname}: ${excerpt(post.content)}`, photos > 0 && `사진 ${photos}장`, files > 0 && `파일 ${files}개`].filter(Boolean).join(', ');
}

type PostRowProps = {
  post: Post;
  now: Date;
  account: number;
  /** 이 화면을 떠나 상세나 프로필로 갈 때 부른다. 새 탭으로 열 때는 부르지 않는다. */
  onOpen?: (postId: number) => void;
};

/**
 * 피드 목록의 한 줄. 사람과 글이 먼저 보인다.
 * 본문과 사진만 링크다. 줄 전체를 덮으면 글을 끌어서 고를 수 없고 좋아요 옆 빈 곳이 엉뚱하게 눌린다.
 */
export function PostRow({ post, now, account, onOpen }: PostRowProps) {
  const textRef = useRef<HTMLSpanElement | null>(null);
  const clamped = useClamped(textRef);
  const { photos, files } = splitAttachments(post.attachments);
  const href = `/feed/${post.id}`;
  const open = () => onOpen?.(post.id);

  return (
    <li data-item-id={post.id} className="grid grid-cols-[40px_1fr] gap-x-3 border-t border-line pb-1 pt-4">
      <MemberLink member={post.author} decorative onOpen={open}><Avatar member={post.author} /></MemberLink>
      <div className="min-w-0">
        <p className="flex flex-wrap items-baseline gap-x-1.5"><MemberLink member={post.author} onOpen={open}><AuthorBadge author={post.author} strong /></MemberLink><RelativeTime value={post.createdAt} now={now} /></p>
        <Link href={href} onNavigate={open} aria-label={linkLabel(post, photos.length, files.length)} className="block rounded-lg">
          <span ref={textRef} className="line-clamp-8 whitespace-pre-wrap leading-relaxed">{post.content}</span>
          {clamped && <span className="text-sm text-ink-faint">더 보기</span>}
          <PhotoGrid photos={photos} nickname={post.author.nickname} />
          {files.length > 0 && <span className="mt-2 block text-sm text-ink-muted">파일 {files.length}개</span>}
        </Link>
        <div className="-ml-2 mt-0.5 flex items-center gap-2">
          <LikeButton kind="post" item={post} account={account} />
          <Link href={href} onNavigate={open} aria-label={`댓글 ${post.commentCount}개 보기`}
            className="inline-flex min-h-11 min-w-11 items-center gap-1.5 rounded-lg px-2 text-[13px] tabular-nums text-ink-muted">
            <CommentIcon /><span aria-hidden="true">{post.commentCount}</span>
          </Link>
        </div>
      </div>
    </li>
  );
}

export function CommentIcon() {
  return (
    <svg aria-hidden="true" viewBox="0 0 24 24" className="size-5" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinejoin="round">
      <path d="M4 5h16v11H9l-5 4z" />
    </svg>
  );
}
