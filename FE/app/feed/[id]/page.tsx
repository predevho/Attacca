'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { useParams } from 'next/navigation';
import { AuthorBadge } from '@/components/feed/AuthorBadge';
import { CommentComposer } from '@/components/feed/CommentComposer';
import { CommentRow } from '@/components/feed/CommentRow';
import { LikeButton } from '@/components/feed/LikeButton';
import { PhotoGrid, photoLabel } from '@/components/feed/PhotoGrid';
import { PostEditor } from '@/components/feed/PostEditor';
import { PostMenu } from '@/components/feed/PostMenu';
import { CommentIcon } from '@/components/feed/PostRow';
import { FileList } from '@/components/files/FileList';
import { PhotoViewer } from '@/components/files/PhotoViewer';
import { PageContainer } from '@/components/layout/PageContainer';
import { Avatar } from '@/components/ui/Avatar';
import { BackLink } from '@/components/ui/BackLink';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { MemberLink } from '@/components/ui/MemberLink';
import { RelativeTime } from '@/components/ui/RelativeTime';
import { deleteBff, getBff, postBff, putBff, type BffResult } from '@/lib/api';
import { splitAttachments } from '@/lib/attachments/split';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import { likeStore } from '@/lib/feed/likeStore';
import { canDelete, canEdit, withCommentDelta, withEdit } from '@/lib/feed/logic';
import type { Comment, Me, Post } from '@/lib/feed/types';
import { useComments } from '@/lib/feed/useComments';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import { useNow } from '@/lib/useNow';

const WIDTH = 'pt-2 md:pt-6';

type PostArticleProps = { post: Post; me: Me | null; now: Date; onEdited: (edited: Post) => void; onComment: () => void };

/** 글 본문과 내 글 관리. */
function PostArticle({ post, me, now, onEdited, onComment }: PostArticleProps) {
  const moveTo = useMoveFromHere();
  const menuRef = useRef<HTMLButtonElement | null>(null);
  const [editing, setEditing] = useState(false);
  const [removing, setRemoving] = useState(false);
  const [viewing, setViewing] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  const { photos, files } = splitAttachments(post.attachments);
  const { nickname } = post.author;

  function closeEditor() {
    setEditing(false);
    menuRef.current?.focus();
  }

  async function save(content: string): Promise<string | null> {
    const r = await putBff<Post>(`/api/bff/feed/posts/${post.id}`, { content });
    if (!r.ok || !r.data) return r.message ?? '수정하지 못했습니다. 다시 시도해 주세요.';
    onEdited(r.data);
    closeEditor();
    return null;
  }

  async function remove() {
    if (removing || !window.confirm('이 게시글을 삭제하시겠습니까? 삭제하면 되돌릴 수 없습니다.')) return;
    setRemoving(true);
    setError(null);
    const r = await deleteBff(`/api/bff/feed/posts/${post.id}`);
    if (r.ok) { moveTo('/feed', 'replace'); return; } // 목록으로 떠나므로 그대로 잠가 둔다
    setRemoving(false);
    setError(r.message ?? '삭제하지 못했습니다. 다시 시도해 주세요.');
  }

  return (
    <article aria-label={`${nickname} 님의 글`}>
      <header className="flex items-center gap-3">
        <MemberLink member={post.author} decorative><Avatar member={post.author} /></MemberLink>
        <div className="min-w-0 flex-1">
          <MemberLink member={post.author}><AuthorBadge author={post.author} strong /></MemberLink>
          <p className="flex gap-1.5 text-[13px] leading-tight text-ink-faint">
            <RelativeTime value={post.createdAt} now={now} />
            {post.updatedAt !== post.createdAt && <span>수정됨</span>}
          </p>
        </div>
        {canDelete(me, post.author.id) && (
          <PostMenu buttonRef={menuRef} disabled={removing} onDelete={remove}
            onEdit={canEdit(me, post.author.id) ? () => setEditing(true) : undefined} />
        )}
      </header>
      {error && <p role="alert" className="mt-2 text-sm text-danger">{error}</p>}

      {editing
        ? <PostEditor content={post.content} onSave={save} onCancel={closeEditor} />
        : <p className="mt-3 whitespace-pre-wrap text-[17px] leading-relaxed">{post.content}</p>}
      <PhotoGrid photos={photos} nickname={nickname} onOpen={setViewing} />
      <FileList files={files} />
      {viewing !== null && (
        <PhotoViewer photos={photos.map((photo, i) => ({ id: photo.id, url: photo.url, label: photoLabel(nickname, i, photos.length) }))}
          index={viewing} onMove={setViewing} onClose={() => setViewing(null)} />
      )}

      <div className="-ml-2 mt-2 flex items-center gap-2">
        <LikeButton kind="post" item={post} account={me?.id} />
        <button type="button" onClick={onComment} aria-label={`댓글 ${post.commentCount}개, 댓글 쓰기`}
          className="inline-flex min-h-11 min-w-11 items-center gap-1.5 rounded-lg px-2 text-[13px] tabular-nums text-ink-muted">
          <CommentIcon /><span aria-hidden="true">{post.commentCount}</span>
        </button>
      </div>
    </article>
  );
}

type CommentSectionProps = { postId: string; me: Me | null; now: Date; inputRef: React.RefObject<HTMLTextAreaElement | null>; onCount: (delta: number) => void };

/** 댓글 목록과 입력. 입력이 글 전체를 기준으로 화면 아래에 붙도록 감싸는 요소를 만들지 않는다. */
function CommentSection({ postId, me, now, inputRef, onCount }: CommentSectionProps) {
  const { comments, written, isLoading, error, loaded, hasMore, loadMore, add, remove } = useComments(postId);
  const [removingId, setRemovingId] = useState<number | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [newestId, setNewestId] = useState<number | null>(null);

  // 방금 쓴 댓글이 화면 밖이면 보이는 곳까지만 움직인다.
  useEffect(() => {
    if (newestId !== null) document.querySelector(`[data-comment-id="${newestId}"]`)?.scrollIntoView({ block: 'nearest' });
  }, [newestId]);

  async function write(content: string): Promise<string | null> {
    const r = await postBff<Comment>(`/api/bff/feed/posts/${postId}/comments`, { content });
    if (!r.ok || !r.data) return r.message ?? '댓글을 등록하지 못했습니다. 다시 시도해 주세요.';
    add(r.data);
    setNewestId(r.data.id);
    onCount(1);
    return null;
  }

  async function removeComment(comment: Comment) {
    if (removingId !== null || !window.confirm('이 댓글을 삭제하시겠습니까? 삭제하면 되돌릴 수 없습니다.')) return;
    setRemovingId(comment.id);
    setNotice(null);
    const r = await deleteBff(`/api/bff/feed/comments/${comment.id}`);
    setRemovingId(null);
    if (!r.ok) { setNotice(r.message ?? '댓글을 삭제하지 못했습니다. 다시 시도해 주세요.'); return; }
    remove(comment.id);
    onCount(-1);
  }

  const row = (comment: Comment) => (
    <CommentRow key={comment.id} comment={comment} now={now} account={me?.id} deleting={removingId === comment.id}
      onDelete={canDelete(me, comment.author.id) ? () => removeComment(comment) : undefined} />
  );
  const more = 'min-h-11 rounded-lg px-2 text-sm font-semibold text-brand';

  return (
    <>
      <section aria-labelledby="comments-title" className="mt-3 border-t border-line pt-4">
        <h2 id="comments-title" className="font-bold">댓글</h2>
        {notice && <p role="alert" className="mt-2 text-sm text-danger">{notice}</p>}
        <ul>{comments.map(row)}</ul>
        {isLoading && <p role="status" className="py-3 text-sm text-ink-faint">댓글을 불러오는 중…</p>}
        {error && (
          <div role="alert" className="flex items-center gap-2 py-2 text-sm text-ink-muted">
            댓글을 불러오지 못했습니다.<button type="button" onClick={loadMore} className={more}>다시 시도</button>
          </div>
        )}
        {/* 자동으로 이어 읽으면 아래의 방금 쓴 댓글이 밀려나므로 직접 누르게 한다. */}
        {hasMore && !isLoading && !error && <button type="button" onClick={loadMore} className={`${more} mt-2`}>댓글 더 보기</button>}
        {written.length > 0 && <ul aria-label="방금 쓴 댓글">{written.map(row)}</ul>}
        {loaded && !hasMore && comments.length + written.length === 0 && <p className="py-6 text-center text-sm text-ink-faint">첫 댓글을 남겨 보세요.</p>}
      </section>
      <CommentComposer inputRef={inputRef} onSubmit={write} />
    </>
  );
}

export default function FeedDetailPage() {
  const { id } = useParams<{ id: string }>();
  const { me, failed: identityFailed } = useRequireMe();
  const now = useNow();
  const commentRef = useRef<HTMLTextAreaElement | null>(null);
  const [post, setPost] = useState<Post | null>(null);
  const [problem, setProblem] = useState<'missing' | 'failed' | null>(null);

  const load = useCallback(async () => {
    const since = likeStore.mark();
    const r = await getBff<Post>(`/api/bff/feed/posts/${id}`);
    if (r.ok && r.data) likeStore.refreshed('post', [r.data.id], since);
    return r;
  }, [id]);

  const show = useCallback((r: BffResult<Post>) => {
    if (r.ok && r.data) { setPost(r.data); setProblem(null); }
    else setProblem(r.status === 404 ? 'missing' : 'failed');
  }, []);

  useEffect(() => {
    let left = false;
    void load().then((r) => { if (!left) show(r); });
    return () => { left = true; };
  }, [load, show]);

  // 단추를 바로 치워 두 번 보내지 않는다. 늦게 온 앞 응답이 새로 읽은 글을 덮으면 안 된다.
  function retry() {
    setProblem(null);
    void load().then(show);
  }

  const back = <BackLink href="/feed">피드</BackLink>;

  if (problem === 'missing') {
    return <PageContainer width="narrow" className={WIDTH}>{back}<p className="py-10 text-center text-ink-muted">삭제되었거나 없는 게시글입니다.</p></PageContainer>;
  }
  if (!post) {
    return (
      <PageContainer width="narrow" className={WIDTH}>
        {back}
        {problem === 'failed'
          ? <LoadFailed onRetry={identityFailed ? undefined : retry} />
          : <p role="status" className="py-10 text-center text-sm text-ink-faint">불러오는 중…</p>}
      </PageContainer>
    );
  }
  return (
    <PageContainer width="narrow" className={WIDTH}>
      {back}
      {identityFailed && <LoadFailed />}
      <PostArticle post={post} me={me} now={now} onEdited={(edited) => setPost((current) => current && withEdit(current, edited))} onComment={() => commentRef.current?.focus()} />
      <CommentSection postId={id} me={me} now={now} inputRef={commentRef}
        onCount={(delta) => setPost((current) => current && withCommentDelta(current, delta))} />
    </PageContainer>
  );
}
