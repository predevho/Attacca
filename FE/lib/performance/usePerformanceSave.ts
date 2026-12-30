'use client';

import { useRef, useState } from 'react';
import { putBff, type BffResult } from '@/lib/api';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import type { Performance, PerformanceFormValues } from '@/lib/performance/types';
import { uploadFile } from '@/lib/uploads/uploadFile';

/**
 * 공연 저장. 글을 먼저 저장하고, 포스터를 골랐으면 이어서 올린다.
 *
 * 포스터만 실패하면 글은 이미 저장된 상태다. 처음부터 다시 보내면 같은 공연이 또 올라가므로
 * `savedId`를 남겨 화면이 포스터만 다시 올리게 한다.
 */
export function usePerformanceSave(account: number, saveBody: (values: PerformanceFormValues) => Promise<BffResult<Performance>>) {
  const moveTo = useMoveFromHere();
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [savedId, setSavedId] = useState<number | null>(null);
  /** 올리기는 마쳤는데 공연에 붙이지 못한 포스터. 다시 누르면 파일을 또 올리지 않는다. */
  const uploadedRef = useRef<{ file: File; uploadId: number } | null>(null);

  function fail(message: string) {
    setSubmitting(false);
    setError(message);
  }

  async function attachPoster(id: number, poster: File): Promise<BffResult> {
    if (uploadedRef.current?.file !== poster) {
      const uploaded = await uploadFile(poster, account);
      if (!uploaded.ok || uploaded.data == null) return uploaded;
      uploadedRef.current = { file: poster, uploadId: uploaded.data };
    }
    const r = await putBff(`/api/bff/performances/${id}/poster`, { uploadId: uploadedRef.current.uploadId }, account);
    // 서버가 이 파일을 거절했다면(하루가 지나 지워진 경우 등) 다음에는 새로 올린다.
    if (!r.ok && r.status !== undefined && r.status < 500) uploadedRef.current = null;
    return r;
  }

  async function uploadPoster(id: number, poster: File) {
    setSubmitting(true);
    setError(null);
    const r = await attachPoster(id, poster);
    if (r.ok) { moveTo(`/performances/${id}`); return; }
    setSavedId(id);
    fail(r.message ?? '포스터를 올리지 못했습니다. 다시 시도해 주세요.');
  }

  async function save(values: PerformanceFormValues, poster: File | null) {
    setSubmitting(true);
    setError(null);
    const r = await saveBody(values);
    if (!r.ok || !r.data) { fail(r.message ?? '저장하지 못했습니다. 다시 시도해 주세요.'); return; }
    if (poster) { await uploadPoster(r.data.id, poster); return; }
    // 상세로 넘어가는 동안 다시 보내지 않도록 잠금을 풀지 않는다.
    moveTo(`/performances/${r.data.id}`);
  }

  return { submitting, error, savedId, save, uploadPoster };
}
