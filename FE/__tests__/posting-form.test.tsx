import { describe, it, expect, vi } from 'vitest';
import { mockUploads, uploadFile } from './helpers/uploadMock';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
vi.mock('@/lib/uploads/uploadFile', (original) => mockUploads(original));

import { PostingForm } from '@/components/recruitment/PostingForm';
import { REGIONS, REQUIRED } from './helpers/recruitment';

const options = [{ code: 'PIANO', label: '피아노' }];

describe('PostingForm', () => {
  it('제목/악기 누락 시 onSubmit 미호출 + 에러', () => {
    const onSubmit = vi.fn();
    render(<PostingForm account={5} regions={REGIONS} options={options} submitting={false} submitLabel="등록" onSubmit={onSubmit} />);
    fireEvent.click(screen.getByRole('button', { name: '등록' }));
    expect(onSubmit).not.toHaveBeenCalled();
    expect(screen.getByText('제목을 입력해 주세요.')).toBeInTheDocument();
  });

  it('유효 입력이면 임시 첨부 ID와 함께 onSubmit', async () => {
    const onSubmit = vi.fn();
    render(<PostingForm account={5} regions={REGIONS} options={options} submitting={false} submitLabel="등록" onSubmit={onSubmit} />);
    fireEvent.change(screen.getByLabelText('제목'), { target: { value: '반주자 구함' } });
    fireEvent.click(screen.getByText('피아노')); // 악기 선택
    fireEvent.change(screen.getByLabelText('시·도'), { target: { value: '11' } });
    fireEvent.change(screen.getByLabelText('시·군·구'), { target: { value: '11650' } });
    fireEvent.click(screen.getByRole('radio', { name: '유급' }));
    fireEvent.click(screen.getByRole('button', { name: '등록' }));
    await waitFor(() => expect(onSubmit).toHaveBeenCalledWith(
      expect.objectContaining({ title: '반주자 구함', parts: [{ instrument: 'PIANO', headcount: '' }], ...REQUIRED }),
      [],
    ));
  });

  it('initial 값으로 필드를 채운다', () => {
    render(<PostingForm account={5} regions={REGIONS} options={options} submitting={false} submitLabel="저장"
      initial={{ title: '기존제목', parts: [{ instrument: 'PIANO', headcount: '' }], ...REQUIRED }} onSubmit={() => {}} />);
    expect((screen.getByLabelText('제목') as HTMLInputElement).value).toBe('기존제목');
  });

  it('오류를 그 칸에 잇고 초점을 옮기며, 고치면 지운다', () => {
    render(<PostingForm account={5} regions={REGIONS} options={options} submitting={false} submitLabel="올리기" initial={{ title: '제목', parts: [{ instrument: 'PIANO', headcount: '0' }], ...REQUIRED }} onSubmit={vi.fn()} />);
    fireEvent.click(screen.getByRole('button', { name: '올리기' }));
    const input = screen.getByLabelText(/모집 인원/);
    expect(input).toHaveFocus();
    expect(input).toHaveAttribute('aria-invalid', 'true');
    expect(input).toHaveAccessibleDescription(expect.stringContaining('모집 인원은 1~999 사이의 숫자로 입력해 주세요.'));
    fireEvent.change(input, { target: { value: '2' } });
    expect(input).not.toHaveAttribute('aria-invalid');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('다른 칸을 고쳐도 남은 오류는 지우지 않는다', () => {
    render(<PostingForm account={5} regions={REGIONS} options={options} submitting={false} submitLabel="올리기" onSubmit={vi.fn()} />);
    fireEvent.click(screen.getByRole('button', { name: '올리기' }));
    fireEvent.change(screen.getByLabelText(/자세한 위치/), { target: { value: '서울' } });
    expect(screen.getByRole('alert')).toHaveTextContent('제목을 입력해 주세요.');
  });

  it('파트를 고르지 않으면 파트 묶음으로 초점을 옮긴다', () => {
    render(<PostingForm account={5} regions={REGIONS} options={options} submitting={false} submitLabel="올리기" initial={{ title: '제목', ...REQUIRED }} onSubmit={vi.fn()} />);
    fireEvent.click(screen.getByRole('button', { name: '올리기' }));
    const group = screen.getByRole('group', { name: '모집 파트' });
    expect(group).toHaveFocus();
    expect(group).toHaveAccessibleDescription('모집 파트를 하나 이상 선택해 주세요.');
  });

  it('보내는 동안에는 버튼도 Enter 제출도 다시 보내지 않는다', () => {
    const onSubmit = vi.fn();
    const { container } = render(<PostingForm account={5} regions={REGIONS} options={options} submitting submitLabel="올리기" initial={{ title: '제목', parts: [{ instrument: 'PIANO', headcount: '' }], ...REQUIRED }} onSubmit={onSubmit} />);
    expect(screen.getByRole('button', { name: '올리기 처리 중' })).toBeDisabled();
    fireEvent.submit(container.querySelector('form')!);
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it('악기 목록을 못 불러오면 알리고 다시 시도하게 한다', () => {
    const retry = vi.fn();
    render(<PostingForm account={5} regions={REGIONS} options={[]} onRetryOptions={retry} submitting={false} submitLabel="올리기" onSubmit={vi.fn()} />);
    expect(screen.getByText('파트 목록을 불러오지 못했습니다.')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: '다시 시도' }));
    expect(retry).toHaveBeenCalledTimes(1);
  });

  it('첨부를 올리기 시작하면 입력을 잠가, 고친 내용이 저장되지 않는 일을 막는다', async () => {
    let finish!: (v: unknown) => void;
    uploadFile.mockReturnValue(new Promise((r) => { finish = r; }));
    const onSubmit = vi.fn().mockResolvedValue(undefined);
    render(<PostingForm account={5} regions={REGIONS} options={options} submitting={false} submitLabel="올리기" initial={{ title: '제목', parts: [{ instrument: 'PIANO', headcount: '' }], ...REQUIRED }} onSubmit={onSubmit} />);
    fireEvent.change(screen.getByLabelText('첨부 파일'), { target: { files: [new File(['x'], 'a.png', { type: 'image/png' })] } });
    fireEvent.click(screen.getByRole('button', { name: '올리기' }));
    expect(screen.getByLabelText('제목')).toBeDisabled();
    expect(screen.getByRole('button', { name: '피아노' })).toBeDisabled();
    finish({ ok: true, data: 3 });
    await waitFor(() => expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ title: '제목' }), [3]));
    // 실패하면 쓰던 내용 그대로 다시 고칠 수 있다.
    await waitFor(() => expect(screen.getByLabelText('제목')).toBeEnabled());
  });

  it('이미 첨부가 5개인 공고에는 더 고르지 못한다', () => {
    render(<PostingForm account={5} regions={REGIONS} options={options} existingAttachments={5} submitting={false} submitLabel="저장" onSubmit={vi.fn()} />);
    expect(screen.getByLabelText('첨부 파일')).toBeDisabled();
    expect(screen.getByText('5/5')).toBeInTheDocument();
  });

  describe('파트별 모집 인원', () => {
    const three = [{ code: 'VIOLIN', label: '바이올린' }, { code: 'VIOLA', label: '비올라' }, { code: 'CELLO', label: '첼로' }];
    const show = (onSubmit = vi.fn(), parts: { instrument: string; headcount: string }[] = []) => {
      render(<PostingForm account={5} regions={REGIONS} options={three} submitting={false} submitLabel="올리기" initial={{ title: '제목', parts, ...REQUIRED }} onSubmit={onSubmit} />);
      return onSubmit;
    };

    it('고른 파트마다 인원 칸이 악기 순서대로 생기고, 해제하면 사라진다', () => {
      show();
      expect(screen.queryByRole('textbox', { name: /모집 인원/ })).not.toBeInTheDocument();
      fireEvent.click(screen.getByRole('button', { name: '첼로' }));
      fireEvent.click(screen.getByRole('button', { name: '바이올린' }));
      expect(screen.getAllByRole('textbox', { name: /모집 인원/ }).map((el) => el.dataset.headcount)).toEqual(['VIOLIN', 'CELLO']);
      fireEvent.click(screen.getByRole('button', { name: '첼로' }));
      expect(screen.queryByLabelText('첼로 모집 인원')).not.toBeInTheDocument();
    });

    it('파트마다 다른 인원을 보내고, 비운 파트는 비운 채로 보낸다', async () => {
      const onSubmit = show(vi.fn(), [{ instrument: 'VIOLIN', headcount: '' }, { instrument: 'CELLO', headcount: '' }]);
      fireEvent.change(screen.getByLabelText('바이올린 모집 인원'), { target: { value: '2' } });
      fireEvent.click(screen.getByRole('button', { name: '올리기' }));
      await waitFor(() => expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({
        parts: [{ instrument: 'VIOLIN', headcount: '2' }, { instrument: 'CELLO', headcount: '' }],
      }), []));
    });

    it('틀린 파트의 칸으로 초점을 옮기고, 다른 파트를 고쳐도 그 오류는 남는다', () => {
      const onSubmit = show(vi.fn(), [{ instrument: 'VIOLIN', headcount: '1' }, { instrument: 'CELLO', headcount: '0' }]);
      fireEvent.click(screen.getByRole('button', { name: '올리기' }));
      const cello = screen.getByLabelText('첼로 모집 인원');
      expect(cello).toHaveFocus();
      expect(screen.getByLabelText('바이올린 모집 인원')).not.toHaveAttribute('aria-invalid');
      fireEvent.change(screen.getByLabelText('바이올린 모집 인원'), { target: { value: '3' } });
      expect(cello).toHaveAttribute('aria-invalid', 'true');
      fireEvent.change(cello, { target: { value: '1' } });
      expect(screen.queryByRole('alert')).not.toBeInTheDocument();
      expect(onSubmit).not.toHaveBeenCalled();
    });
  });

  describe('지역과 보수', () => {
    const parts = [{ instrument: 'PIANO', headcount: '' }];
    const show = (over: Partial<React.ComponentProps<typeof PostingForm>> = {}) =>
      render(<PostingForm account={5} regions={REGIONS} options={options} submitting={false} submitLabel="올리기" initial={{ title: '제목', parts }} onSubmit={vi.fn()} {...over} />);
    const press = () => fireEvent.click(screen.getByRole('button', { name: '올리기' }));

    it('고르지 않으면 지역, 보수 순서로 알리고 그 칸으로 초점을 옮긴다', () => {
      show();
      press();
      const sido = screen.getByLabelText('시·도');
      expect(sido).toHaveFocus();
      expect(sido).toHaveAccessibleDescription('활동 지역을 골라 주세요.');
      fireEvent.change(sido, { target: { value: 'ONLINE' } });
      press();
      expect(screen.getByRole('radio', { name: '유급' })).toHaveFocus();
      expect(screen.getByRole('alert')).toHaveTextContent('보수를 골라 주세요.');
    });

    it('시·군·구는 시·도를 고른 뒤에 나오고, 시·도를 바꾸면 처음부터 다시 고른다', () => {
      show();
      expect(screen.queryByLabelText('시·군·구')).not.toBeInTheDocument();
      fireEvent.change(screen.getByLabelText('시·도'), { target: { value: '11' } });
      expect(screen.getByLabelText('시·군·구')).toHaveDisplayValue('서울특별시 전체');
      fireEvent.change(screen.getByLabelText('시·군·구'), { target: { value: '11650' } });
      expect(screen.getByLabelText('시·도')).toHaveDisplayValue('서울특별시');
      fireEvent.change(screen.getByLabelText('시·도'), { target: { value: '26' } });
      expect(screen.getByLabelText('시·군·구')).toHaveDisplayValue('부산광역시 전체');
      fireEvent.change(screen.getByLabelText('시·도'), { target: { value: 'ONLINE' } });
      expect(screen.queryByLabelText('시·군·구')).not.toBeInTheDocument();
    });

    it('폐지된 지역으로 올린 공고를 고칠 때 지역 이름이 보이고 그대로 저장된다', async () => {
      const onSubmit = vi.fn();
      show({ initial: { title: '제목', parts, region: '28110', payType: 'UNPAID' }, currentRegion: { code: '28110', name: '인천광역시 중구' }, onSubmit });
      expect(screen.getByLabelText('시·도')).toHaveDisplayValue('인천광역시 중구');
      press();
      await waitFor(() => expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ region: '28110', payType: 'UNPAID' }), []));
    });

    it('지역 목록을 못 불러오면 알리고 다시 시도하게 한다', () => {
      const retry = vi.fn();
      show({ regions: [], onRetryRegions: retry });
      expect(screen.getByText('지역 목록을 불러오지 못했습니다.')).toBeInTheDocument();
      fireEvent.click(screen.getByRole('button', { name: '다시 시도' }));
      expect(retry).toHaveBeenCalledTimes(1);
    });
  });
});
