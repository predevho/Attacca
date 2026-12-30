import { AuthorBadge } from '@/components/feed/AuthorBadge';
import { LikeButton } from '@/components/feed/LikeButton';
import { Avatar } from '@/components/ui/Avatar';
import { MemberLink } from '@/components/ui/MemberLink';
import { RelativeTime } from '@/components/ui/RelativeTime';
import type { Comment } from '@/lib/feed/types';

type CommentRowProps = {
  comment: Comment;
  now: Date;
  account: number | undefined;
  /** 지울 수 있을 때만 준다. */
  onDelete?: () => void;
  deleting?: boolean;
};

export function CommentRow({ comment, now, account, onDelete, deleting = false }: CommentRowProps) {
  return (
    <li data-comment-id={comment.id} className="grid scroll-mb-4 grid-cols-[32px_1fr] gap-x-3 pt-4">
      <MemberLink member={comment.author} decorative><Avatar member={comment.author} size="sm" /></MemberLink>
      <div className="min-w-0">
        <p className="flex flex-wrap items-baseline gap-x-1.5 text-sm"><MemberLink member={comment.author}><AuthorBadge author={comment.author} strong /></MemberLink><RelativeTime value={comment.createdAt} now={now} /></p>
        <p className="whitespace-pre-wrap leading-relaxed">{comment.content}</p>
        <div className="-ml-2 flex items-center gap-2">
          <LikeButton kind="comment" item={comment} account={account} />
          {onDelete && (
            <button type="button" onClick={onDelete} disabled={deleting} aria-label={`${comment.author.nickname} 님의 댓글 삭제`}
              className="min-h-11 min-w-11 rounded-lg px-2 text-[13px] text-ink-faint disabled:opacity-50">{deleting ? '삭제 중…' : '삭제'}</button>
          )}
        </div>
      </div>
    </li>
  );
}
