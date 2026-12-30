'use client';

import { FollowCountLinks } from '@/components/follow/FollowCountLinks';
import { PageContainer } from '@/components/layout/PageContainer';
import { Button } from '@/components/ui/Button';
import { ListSkeleton } from '@/components/ui/ListSkeleton';
import { LoadFailed } from '@/components/ui/LoadFailed';
import { ProfileEditForm } from '@/features/profile/components/ProfileEditForm';
import { ProfileImageControl } from '@/features/profile/components/ProfileImageControl';
import { ProfileLinks, ProfileView } from '@/features/profile/components/ProfileView';
import { useProfileEditor } from '@/features/profile/hooks/useProfileEditor';
import { useInstrumentOptions } from '@/lib/recruitment/useInstrumentOptions';
import { useFocusBack } from '@/lib/useFocusBack';

export default function ProfilePage() {
  const editor = useProfileEditor();
  const { me, profile, draft, error, notice, uploading } = editor;
  const instruments = useInstrumentOptions();
  const editButtonRef = useFocusBack(draft !== null);

  function content() {
    if (editor.identityFailed) return <LoadFailed />;
    if (editor.profileFailed) return <LoadFailed message="프로필을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요." onRetry={editor.retryProfile} />;
    if (!me || !profile) return <ListSkeleton rows={3} />;
    if (draft) {
      return (
        <ProfileEditForm options={instruments.options} onRetryOptions={instruments.retry} draft={draft} error={error} saving={editor.saving}
          onToggleInstrument={editor.toggleInstrument} onBioChange={editor.changeBio} onSave={editor.save} onCancel={editor.cancelEdit} />
      );
    }
    return (
      <>
        <ProfileView me={me} profile={profile} instruments={instruments} actions={
          <>
            <FollowCountLinks account={me.id} />
            <div className="mt-3 flex flex-wrap gap-2">
              <Button ref={editButtonRef} type="button" variant="secondary" disabled={uploading} onClick={editor.startEdit} className="min-h-11 px-4">프로필 수정</Button>
              <ProfileImageControl hasImage={profile.profileImageUrl !== null} uploading={uploading} onChange={editor.changeImage} />
            </div>
            {error && <p role="alert" className="mt-3 text-sm text-danger">{error}</p>}
            <p role="status" className="text-sm text-ink-muted">{notice && <span className="mt-3 block">{notice}</span>}</p>
          </>
        } />
        <ProfileLinks />
      </>
    );
  }

  return <PageContainer width="narrow" className="pb-10 pt-6 md:pt-10">{content()}</PageContainer>;
}
