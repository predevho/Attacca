'use client';

import type { RefObject } from 'react';
import { MoreMenu } from '@/components/ui/MoreMenu';

type PostMenuProps = {
  /** 고친 뒤 초점을 돌려줄 때 쓴다. */
  buttonRef?: RefObject<HTMLButtonElement | null>;
  disabled: boolean;
  onEdit?: () => void;
  onDelete: () => void;
};

/** 내 글(또는 관리자)에만 보이는 메뉴. */
export function PostMenu({ buttonRef, disabled, onEdit, onDelete }: PostMenuProps) {
  return (
    <MoreMenu label="글 메뉴" buttonRef={buttonRef} disabled={disabled}
      items={[...(onEdit ? [{ label: '수정', onSelect: onEdit }] : []), { label: '삭제', onSelect: onDelete, danger: true }]} />
  );
}
