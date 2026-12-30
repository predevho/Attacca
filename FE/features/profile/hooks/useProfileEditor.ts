import { useEffect, useState, type ChangeEvent } from 'react';
import { changeProfileImage, saveProfile } from '@/features/profile/api/profileApi';
import { MAX_INSTRUMENTS, type Profile } from '@/features/profile/model/profile';
import { useRequireMe } from '@/lib/auth/useRequireMe';
import { failureMessage } from '@/lib/failureMessage';
import { useMoveFromHere } from '@/lib/navigation/useMoveFromHere';
import { imageProblem } from '@/lib/uploads/uploadFile';
import { useLoad } from '@/lib/useLoad';

/**
 * 내 프로필을 읽고, 악기·소개를 고치고, 사진을 바꾼다.
 * 사진을 올리는 동안에는 수정을 시작할 수 없고, 수정하는 동안에는 사진을 바꿀 수 없다.
 */
export function useProfileEditor() {
  const moveTo = useMoveFromHere();
  const { me, failed: identityFailed } = useRequireMe();
  const loaded = useLoad<Profile>('/api/bff/me');
  // 이 화면에서 바꾼 값만 불러온 프로필 위에 덮는다.
  const [changed, setChanged] = useState<Partial<Profile>>({});
  const [draft, setDraft] = useState<{ instruments: string[]; bio: string } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState<'saving' | 'uploading' | null>(null);

  const profile = loaded.data && { ...loaded.data, ...changed };

  // 신원은 확인됐는데 그 뒤에 로그인이 끝난 경우. 신원부터 끝났으면 useRequireMe가 보낸다.
  const signedOut = me !== null && loaded.code === 401;
  useEffect(() => { if (signedOut) moveTo('/login'); }, [signedOut, moveTo]);

  function startEdit() {
    if (!profile || busy) return;
    setDraft({ instruments: profile.instruments, bio: profile.bio ?? '' });
    setError(null);
    setNotice(null);
  }

  function toggleInstrument(code: string) {
    if (!draft) return;
    const { instruments } = draft;
    if (!instruments.includes(code) && instruments.length >= MAX_INSTRUMENTS) {
      setError(`악기는 최대 ${MAX_INSTRUMENTS}개까지 선택할 수 있습니다.`);
      return;
    }
    setError(null);
    setDraft({ ...draft, instruments: instruments.includes(code) ? instruments.filter((item) => item !== code) : [...instruments, code] });
  }

  async function save() {
    if (busy || !draft) return;
    setBusy('saving');
    setError(null);
    const response = await saveProfile(draft);
    setBusy(null);
    if (response.ok && response.data) {
      const { instruments, bio } = response.data;
      setChanged((current) => ({ ...current, instruments, bio }));
      setDraft(null);
    } else {
      setError(failureMessage(response, '저장하지 못했습니다. 다시 시도해 주세요.'));
    }
  }

  async function changeImage(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0];
    // 비워 두어야 같은 파일을 다시 골라도 알아챈다.
    event.target.value = '';
    if (!file || busy || !me) return;
    setNotice(null);
    const problem = imageProblem(file);
    if (problem) {
      setError(problem);
      return;
    }
    setError(null);
    setBusy('uploading');
    const response = await changeProfileImage(me.id, file);
    setBusy(null);
    if (response.ok && response.data) {
      const { profileImageUrl } = response.data;
      setChanged((current) => ({ ...current, profileImageUrl }));
      setNotice('사진을 바꿨습니다.');
    } else {
      setError(failureMessage(response, '사진을 올리지 못했습니다. 다시 시도해 주세요.'));
    }
  }

  return {
    me, profile, identityFailed,
    profileFailed: loaded.status === 'failed' && !signedOut,
    retryProfile: loaded.retry,
    draft, error, notice,
    saving: busy === 'saving',
    uploading: busy === 'uploading',
    startEdit, toggleInstrument, save, changeImage,
    changeBio: (bio: string) => setDraft((current) => current && { ...current, bio }),
    cancelEdit: () => { setDraft(null); setError(null); },
  };
}
