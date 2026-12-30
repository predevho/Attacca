import { describe, it, expect, vi } from 'vitest';
import { act, render, screen, fireEvent, waitFor } from '@testing-library/react';
import { ApplicantList } from '@/components/recruitment/ApplicantList';
import { applicationOf } from './helpers/recruitment';

const options = [{ code: 'PIANO', label: '피아노' }, { code: 'CELLO', label: '첼로' }];
const pending = applicationOf();
const accepted = applicationOf({ id: 2, applicant: { id: 3, nickname: '지원자2', verified: true }, instrument: 'CELLO', message: '경력 5년', status: 'ACCEPTED' });
const canceled = (by: 'APPLICANT' | 'AUTHOR') => ({ ...accepted, status: 'CANCELED' as const, cancellation: { by, reason: '일정이 겹쳤습니다', canceledAt: '2026-12-30T10:00:00' } });

type Props = React.ComponentProps<typeof ApplicantList>;
const show = (over: Partial<Props> = {}) => render(
  <ApplicantList applications={[pending, accepted]} options={options} onAccept={() => {}} onReject={() => {}} onCancel={async () => true} {...over} />,
);

describe('ApplicantList', () => {
  it('지원자마다 어느 파트에 지원했는지, 메시지와 상태를 보여준다', () => {
    show();
    const rows = screen.getAllByRole('listitem');
    expect(rows[0]).toHaveTextContent('지원자1');
    expect(rows[0]).toHaveTextContent('피아노');
    expect(rows[0]).toHaveTextContent('잘 부탁드립니다');
    expect(rows[1]).toHaveTextContent('첼로');
    expect(rows[1]).toHaveTextContent('수락됨');
  });

  it('대기 중인 지원에만 수락/거절 버튼이 있다', () => {
    show();
    expect(screen.getAllByRole('button', { name: /수락$/ })).toHaveLength(1);
    expect(screen.getAllByRole('button', { name: /거절$/ })).toHaveLength(1);
  });

  it('수락 클릭 시 해당 지원 id로 onAccept', () => {
    const onAccept = vi.fn();
    show({ onAccept });
    fireEvent.click(screen.getByRole('button', { name: '지원자1 수락' }));
    expect(onAccept).toHaveBeenCalledWith(1);
  });

  it('인원이 찬 파트의 지원은 수락할 수 없지만 거절은 할 수 있고, 이유를 알려 준다', () => {
    show({ fullParts: ['PIANO'] });
    expect(screen.getByRole('button', { name: '지원자1 수락' })).toBeDisabled();
    expect(screen.getByRole('button', { name: '지원자1 거절' })).toBeEnabled();
    expect(screen.getByText(/인원이 모두 찼습니다/)).toBeInTheDocument();
  });

  it('다른 파트가 찬 것은 상관없다', () => {
    show({ fullParts: ['CELLO'] });
    expect(screen.getByRole('button', { name: '지원자1 수락' })).toBeEnabled();
  });

  it('실패한 이유를 그 지원 줄에 보여준다', () => {
    show({ error: { id: 2, message: '이미 처리된 지원입니다' } });
    expect(screen.getByRole('alert').closest('li')).toHaveTextContent('지원자2');
  });

  it('지원자 없으면 안내', () => {
    show({ applications: [] });
    expect(screen.getByText('아직 지원자가 없습니다.')).toBeInTheDocument();
  });

  it('한 지원을 처리하는 동안 모든 버튼을 잠근다', () => {
    show({ pendingId: 1 });
    screen.getAllByRole('button').forEach((b) => expect(b).toBeDisabled());
  });
});

describe('수락 취소', () => {
  const open = () => {
    fireEvent.click(screen.getByRole('button', { name: '지원자2 수락 취소' }));
    return screen.getByLabelText('취소 사유');
  };
  const submit = () => fireEvent.click(screen.getByRole('button', { name: '수락 취소하기' }));

  it('누르면 사유 칸이 열려 초점이 가고, 사유가 지원자에게 보인다고 알린다', () => {
    show();
    const input = open();
    expect(input).toHaveFocus();
    expect(input).toHaveAccessibleDescription('지원자에게 그대로 보입니다. 취소하면 되돌릴 수 없습니다.');
  });

  it('사유가 비면 보내지 않는다', () => {
    const onCancel = vi.fn();
    show({ onCancel });
    const input = open();
    fireEvent.change(input, { target: { value: '  ' } });
    submit();
    expect(onCancel).not.toHaveBeenCalled();
    expect(input).toHaveAttribute('aria-invalid', 'true');
    expect(input).toHaveFocus();
  });

  it('사유 앞뒤 빈칸을 떼고 보낸다', async () => {
    const onCancel = vi.fn().mockResolvedValue(false);
    show({ onCancel });
    fireEvent.change(open(), { target: { value: ' 일정이 바뀌었습니다 ' } });
    await act(async () => { submit(); });
    expect(onCancel).toHaveBeenCalledWith(2, '일정이 바뀌었습니다');
  });

  it('닫으면 버튼으로 초점이 돌아가고, 다시 열면 쓰던 사유가 남아 있다', async () => {
    show();
    fireEvent.change(open(), { target: { value: '쓰던 사유' } });
    fireEvent.click(screen.getByRole('button', { name: '닫기' }));
    expect(screen.getByRole('button', { name: '지원자2 수락 취소' })).toHaveFocus();
    expect(open()).toHaveValue('쓰던 사유');
  });

  it('취소에 성공하면 폼이 사라진 자리의 취소 안내로 초점이 간다', async () => {
    const props = { options, onAccept: () => {}, onReject: () => {}, onCancel: async () => true };
    const { rerender } = render(<ApplicantList applications={[accepted]} {...props} />);
    fireEvent.change(open(), { target: { value: '사유' } });
    await act(async () => { submit(); });
    rerender(<ApplicantList applications={[canceled('AUTHOR')]} {...props} />);
    await waitFor(() => expect(document.activeElement).toHaveTextContent('내가 참여를 취소했습니다.'));
  });

  it('누가 왜 취소했는지 보여주고, 이미 취소된 지원에는 버튼이 없다', () => {
    show({ applications: [canceled('APPLICANT')] });
    expect(screen.getByText('지원자가 참여를 취소했습니다.')).toBeInTheDocument();
    expect(screen.getByText('일정이 겹쳤습니다')).toBeInTheDocument();
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
  });
});
