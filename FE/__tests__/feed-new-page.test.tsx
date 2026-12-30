import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { mockUploads, uploadFile } from './helpers/uploadMock';

const push = vi.fn();
const replace = vi.fn();
vi.mock('next/navigation', () => ({ useRouter: () => ({ push, replace }) }));
const getBff = vi.fn();
const postBff = vi.fn();
vi.mock('@/lib/api', () => ({ getBff: (...a: unknown[]) => getBff(...a), postBff: (...a: unknown[]) => postBff(...a) }));
vi.mock('@/lib/uploads/uploadFile', (original) => mockUploads(original));

import FeedNewPage from '@/app/feed/new/page';

const image = new File(['x'], 'a.png', { type: 'image/png' });
beforeEach(() => {
  vi.clearAllMocks();
  getBff.mockResolvedValue({ ok: true, data: { id: 5 }, message: null });
});
async function fill(content: string) {
  render(<FeedNewPage />);
  fireEvent.change(await screen.findByRole('textbox', { name: '게시글 내용' }), { target: { value: content } });
}
const attach = () => fireEvent.change(screen.getByLabelText('첨부 파일'), { target: { files: [image] } });
const submit = () => fireEvent.click(screen.getByRole('button', { name: '올리기' }));

describe('글쓰기', () => {
  it('올리면 새 글로 가고, 떠날 때까지 잠가 둔다', async () => {
    postBff.mockResolvedValue({ ok: true, data: { id: 9 }, message: null });
    await fill(' 새글 ');
    submit();
    await waitFor(() => expect(replace).toHaveBeenCalledWith('/feed/9'));
    expect(postBff).toHaveBeenCalledWith('/api/bff/feed/posts', { content: '새글', attachmentIds: [] }, 5);
    expect(screen.getByRole('textbox')).toBeDisabled();
    expect(screen.getByRole('button', { name: '올리는 중' })).toBeDisabled();
  });

  it('빈칸만 있으면 올릴 수 없다', async () => {
    await fill('   ');
    expect(screen.getByRole('button', { name: '올리기' })).toBeDisabled();
  });

  it('글이 실패하면 쓴 글과 올린 파일을 남기고, 다시 보낼 때 파일을 또 올리지 않는다', async () => {
    uploadFile.mockResolvedValue({ ok: true, data: 31, message: null });
    postBff.mockResolvedValueOnce({ ok: false, message: '잠시 후' }).mockResolvedValueOnce({ ok: true, data: { id: 9 } });
    await fill('새글');
    attach();
    submit();
    expect(await screen.findByRole('alert')).toHaveTextContent('잠시 후');
    expect(screen.getAllByRole('alert')).toHaveLength(1);
    expect(screen.getByRole('textbox')).toHaveValue('새글');
    submit();
    await waitFor(() => expect(replace).toHaveBeenCalledWith('/feed/9'));
    expect(uploadFile).toHaveBeenCalledOnce();
    expect(postBff).toHaveBeenLastCalledWith('/api/bff/feed/posts', { content: '새글', attachmentIds: [31] }, 5);
  });

  it('파일을 못 올리면 글을 보내지 않는다', async () => {
    uploadFile.mockResolvedValue({ ok: false, message: '파일 저장 실패' });
    await fill('새글');
    attach();
    submit();
    expect(await screen.findByRole('alert')).toHaveTextContent('파일 저장 실패');
    expect(postBff).not.toHaveBeenCalled();
    expect(screen.getByRole('textbox')).toBeEnabled();
  });

  it('형식이 다른 파일은 파일 칸에 이유를 잇는다', async () => {
    await fill('새글');
    const input = screen.getByLabelText('첨부 파일');
    fireEvent.change(input, { target: { files: [new File(['m'], 'memo.txt', { type: 'text/plain' })] } });
    expect(input).toHaveAttribute('aria-invalid', 'true');
    expect(input).toHaveAccessibleDescription(/JPG, PNG, WebP 또는 PDF/);
  });

  it('기다리다 다른 화면으로 갔으면 끌고 가지 않는다', async () => {
    let finish!: (r: unknown) => void;
    postBff.mockReturnValue(new Promise((r) => { finish = r; }));
    render(<div />);
    const view = render(<FeedNewPage />);
    fireEvent.change(await screen.findByRole('textbox'), { target: { value: '새글' } });
    submit();
    await waitFor(() => expect(postBff).toHaveBeenCalled());
    view.unmount();
    await act(async () => { finish({ ok: true, data: { id: 9 } }); });
    expect(replace).not.toHaveBeenCalled();
  });
});
