import type { AttachmentFile } from '@/lib/feed/types';

export function splitAttachments(attachments: AttachmentFile[] = []) {
  const isPhoto = (file: AttachmentFile) => file.contentType.startsWith('image/');
  return { photos: attachments.filter(isPhoto), files: attachments.filter((file) => !isPhoto(file)) };
}
