import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';

const push = vi.fn();
vi.mock('next/navigation', () => ({ useRouter: () => ({ push }) }));
const getBff = vi.fn(); const postBff = vi.fn();
vi.mock('@/lib/api', () => ({ getBff: (p: string) => getBff(p), postBff: (...a: unknown[]) => postBff(...a) }));

import { REGIONS } from './helpers/recruitment';
import NewRecruitmentPage from '@/app/recruitments/new/page';

beforeEach(() => {
  push.mockReset(); getBff.mockReset(); postBff.mockReset();
  getBff.mockImplementation((p: string) => {
    if (p.startsWith('/api/bff/me/identity')) return Promise.resolve({ ok: true, data: { id: 9, nickname: 'A', role: 'USER', verified: false } });
    if (p.endsWith('/regions')) return Promise.resolve({ ok: true, data: REGIONS });
    if (p.startsWith('/api/bff/profile-options')) return Promise.resolve({ ok: true, data: { instruments: [{ code: 'PIANO', label: '피아노' }] } });
    return Promise.resolve({ ok: false, message: 'x' });
  });
});

/** 꼭 골라야 하는 지역과 보수를 고른다. */
async function chooseRequired() {
  await screen.findByRole('option', { name: '온라인' });
  fireEvent.change(screen.getByLabelText('시·도'), { target: { value: 'ONLINE' } });
  fireEvent.click(screen.getByRole('radio', { name: '협의' }));
}

describe('NewRecruitmentPage', () => {
  it('등록 성공 시 상세로 이동', async () => {
    postBff.mockResolvedValue({ ok: true, data: { id: 42 } });
    render(<NewRecruitmentPage />);
    fireEvent.change(await screen.findByLabelText('제목'), { target: { value: '반주자 구함' } });
    fireEvent.click(screen.getByText('피아노'));
    await chooseRequired();
    fireEvent.click(screen.getByRole('button', { name: '올리기' }));
    await waitFor(() => expect(push).toHaveBeenCalledWith('/recruitments/42'));
    expect(postBff).toHaveBeenCalledWith('/api/bff/recruitments', expect.objectContaining({ parts: [{ instrument: 'PIANO', headcount: null }], region: 'ONLINE', payType: 'NEGOTIABLE' }), 9);
  });

  it('기다리는 사이 다른 화면으로 갔으면 끌고 가지 않는다', async () => {
    let finish!: (v: unknown) => void;
    postBff.mockReturnValue(new Promise((r) => { finish = r; }));
    const { unmount } = render(<NewRecruitmentPage />);
    fireEvent.change(await screen.findByLabelText('제목'), { target: { value: 'X' } });
    fireEvent.click(await screen.findByText('피아노'));
    await chooseRequired();
    fireEvent.click(screen.getByRole('button', { name: '올리기' }));
    await waitFor(() => expect(postBff).toHaveBeenCalled());
    unmount();
    finish({ ok: true, data: { id: 42 } });
    await new Promise((r) => setTimeout(r, 0));
    expect(push).not.toHaveBeenCalled();
  });

  it('등록 실패 시 에러 노출', async () => {
    postBff.mockResolvedValue({ ok: false, message: '등록 실패' });
    render(<NewRecruitmentPage />);
    fireEvent.change(await screen.findByLabelText('제목'), { target: { value: 'X' } });
    fireEvent.click(screen.getByText('피아노'));
    await chooseRequired();
    fireEvent.click(screen.getByRole('button', { name: '올리기' }));
    expect(await screen.findByText('등록 실패')).toBeInTheDocument();
  });

  it('올리기에 실패해도 쓰던 내용이 남고, 악기 목록은 다시 불러올 수 있다', async () => {
    let optionsOk = false;
    getBff.mockImplementation(async (p: string) => {
      if (p.includes('identity')) return { ok: true, data: { id: 9, nickname: 'A', role: 'USER', verified: false } };
      if (p.endsWith('/regions')) return { ok: true, data: REGIONS };
      return optionsOk ? { ok: true, data: { instruments: [{ code: 'PIANO', label: '피아노' }] } } : { ok: false, message: 'x' };
    });
    postBff.mockResolvedValue({ ok: false, message: '등록 실패' });
    render(<NewRecruitmentPage />);
    fireEvent.change(await screen.findByLabelText('제목'), { target: { value: '반주자 구함' } });
    optionsOk = true;
    fireEvent.click(await screen.findByRole('button', { name: '다시 시도' }));
    fireEvent.click(await screen.findByText('피아노'));
    await chooseRequired();
    fireEvent.click(screen.getByRole('button', { name: '올리기' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('등록 실패');
    expect(screen.getByLabelText('제목')).toHaveValue('반주자 구함');
  });

  it('성공한 뒤 상세로 넘어가는 동안 다시 보내지 못한다', async () => {
    postBff.mockResolvedValue({ ok: true, data: { id: 42 } });
    render(<NewRecruitmentPage />);
    fireEvent.change(await screen.findByLabelText('제목'), { target: { value: 'X' } });
    fireEvent.click(await screen.findByText('피아노'));
    await chooseRequired();
    fireEvent.click(await screen.findByRole('button', { name: '올리기' }));
    await waitFor(() => expect(push).toHaveBeenCalledTimes(1));
    expect(screen.getByRole('button', { name: '올리기 처리 중' })).toBeDisabled();
  });
});
