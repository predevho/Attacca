import type { ChangeEvent } from 'react';
import { IMAGE_ACCEPT } from '@/lib/uploads/uploadFile';

type ProfileImageControlProps = {
  hasImage: boolean;
  uploading: boolean;
  onChange: (event: ChangeEvent<HTMLInputElement>) => void;
};

/** 사진 고르기. 진짜 파일 입력을 눈에만 안 보이게 두어 Tab과 Enter로도 열 수 있다. */
export function ProfileImageControl({ hasImage, uploading, onChange }: ProfileImageControlProps) {
  const label = uploading ? '올리는 중' : hasImage ? '사진 바꾸기' : '사진 올리기';
  return (
    <label className={`relative inline-flex min-h-11 items-center rounded-lg border border-line px-4 text-sm focus-within:outline-2 focus-within:outline-offset-2 focus-within:outline-focus ${uploading ? 'opacity-50' : 'cursor-pointer'}`}>
      {label}
      {/* 올리는 동안 disabled로 잠그면 초점이 사라지므로 누르는 것만 막는다. */}
      <input type="file" accept={IMAGE_ACCEPT} aria-disabled={uploading || undefined} onChange={onChange}
        onClick={(event) => { if (uploading) event.preventDefault(); }} className="sr-only" />
    </label>
  );
}
