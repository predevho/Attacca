import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';

const api = vi.hoisted(() => ({ getBff: vi.fn(), patchBff: vi.fn(), postBff: vi.fn(), deleteBff: vi.fn() }));
vi.mock('@/lib/api', () => ({ ...api, putBff: vi.fn() }));

import { NicknameSection } from '@/features/profile/components/NicknameSection';
import type { Me } from '@/lib/feed/types';

const PATH = '/api/bff/members/me/nickname-change';
const MEMBER = { id: 7, nickname: '첼리스트', role: 'USER', verified: false, hasPassword: true } as Me;
const PERFORMER = { ...MEMBER, verified: true };
const change = (status: string, more = {}) => ({ id: 1, memberId: 7, previousNickname: '첼리스트', requestedNickname: '새이름', status, decisionReason: null, decidedAt: null, createdAt: '2026-12-30T10:00:00', ...more });
const ok = (data: unknown = null) => ({ ok: true, status: 200, data, message: null });
const fail = (status: number, message: string | null = null) => ({ ok: false, status, data: null, message });

/** 서버가 지금 알고 있는 이름과 신청. */
function server(me: Me, latest: unknown = null) {
  api.getBff.mockImplementation(async (path: string) => ok(path === PATH ? latest : me));
}

beforeEach(() => vi.clearAllMocks());

async function write(label: string, value: string, button: string) {
  const input = await screen.findByRole('textbox', { name: label });
  await userEvent.clear(input);
  if (value) await userEvent.type(input, value);
  await userEvent.click(screen.getByRole('button', { name: button }));
}

describe('일반 회원의 닉네임', () => {
  it('바로 바꾸고 알린다. 심사 신청은 읽지 않는다', async () => {
    api.patchBff.mockResolvedValue(ok());
    render(<NicknameSection me={MEMBER} />);
    await write('닉네임', ' 새이름 ', '닉네임 변경');
    expect(await screen.findByText('닉네임을 바꿨습니다.')).toBeInTheDocument();
    expect(api.patchBff).toHaveBeenCalledWith('/api/bff/members/me', { nickname: '새이름' }, 7);
    expect(screen.getByRole('textbox', { name: '닉네임' })).toHaveValue('새이름');
    expect(api.getBff).not.toHaveBeenCalled();
  });

  it.each([['', '닉네임을 입력해 주세요.'], ['가', '2자 이상 20자 이하로 입력해 주세요.'], ['첼리스트', '지금 쓰는 닉네임과 같습니다.']])(
    '"%s"는 보내지 않고 칸으로 돌아간다', async (value, reason) => {
      render(<NicknameSection me={MEMBER} />);
      await write('닉네임', value, '닉네임 변경');
      expect(screen.getByRole('alert')).toHaveTextContent(reason);
      expect(screen.getByRole('textbox', { name: '닉네임' })).toHaveFocus();
      expect(api.patchBff).not.toHaveBeenCalled();
    });

  it('이미 쓰는 이름이면 쓴 것을 남기고 이유를 알린다', async () => {
    server(MEMBER);
    api.patchBff.mockResolvedValue(fail(409, '이미 사용 중인 닉네임입니다.'));
    render(<NicknameSection me={MEMBER} />);
    await write('닉네임', '새이름', '닉네임 변경');
    expect(await screen.findByRole('alert')).toHaveTextContent('이미 사용 중인 닉네임입니다.');
    expect(screen.getByRole('textbox', { name: '닉네임' })).toHaveValue('새이름');
  });
});

describe('인증 연주자의 닉네임', () => {
  it('신청하면 심사 중으로 바뀌고 지금 이름을 계속 쓴다고 알린다', async () => {
    server(PERFORMER);
    api.postBff.mockResolvedValue(ok(change('PENDING')));
    render(<NicknameSection me={PERFORMER} />);
    await write('새 닉네임', '새이름', '변경 신청');
    expect(await screen.findByText('심사 중')).toBeInTheDocument();
    expect(screen.getByText(/지금 닉네임\(첼리스트\)을 그대로/)).toBeInTheDocument();
    expect(api.postBff).toHaveBeenCalledWith(PATH, { nickname: '새이름' }, 7);
    expect(screen.getByRole('heading', { name: '닉네임' })).toHaveFocus();
    expect(screen.queryByLabelText('새 닉네임')).not.toBeInTheDocument();
  });

  it('심사 중이면 새 신청서를 열지 않고, 취소하면 다시 신청할 수 있다', async () => {
    server(PERFORMER, change('PENDING'));
    api.deleteBff.mockResolvedValue(ok(change('CANCELED')));
    render(<NicknameSection me={PERFORMER} />);
    await userEvent.click(await screen.findByRole('button', { name: '신청 취소' }));
    expect(await screen.findByText('변경 신청을 취소했습니다.')).toBeInTheDocument();
    expect(api.deleteBff).toHaveBeenCalledWith(`${PATH}/1`, 7);
    expect(api.getBff).toHaveBeenCalledWith(PATH, 7);
    expect(api.getBff).toHaveBeenCalledWith('/api/bff/me/identity', 7);
    expect(screen.getByRole('button', { name: '변경 신청' })).toBeInTheDocument();
  });

  it('취소하기 전에 승인됐으면 바뀐 이름을 다시 읽는다', async () => {
    server(PERFORMER, change('PENDING'));
    render(<NicknameSection me={PERFORMER} />);
    const cancel = await screen.findByRole('button', { name: '신청 취소' });
    api.deleteBff.mockResolvedValue(fail(409, '이미 종결된 신청은 다시 처리할 수 없습니다.'));
    server({ ...PERFORMER, nickname: '새이름' }, change('APPROVED'));
    await userEvent.click(cancel);
    expect(await screen.findByLabelText('새 닉네임')).toHaveValue('새이름');
    expect(screen.getByRole('alert')).toHaveTextContent('이미 종결된 신청');
  });

  it('거절된 이유를 보이고 다시 신청할 수 있다', async () => {
    server(PERFORMER, change('REJECTED', { decisionReason: '단체 이름입니다' }));
    render(<NicknameSection me={PERFORMER} />);
    expect(await screen.findByText('단체 이름입니다')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '변경 신청' })).toBeInTheDocument();
  });

  it('신청 상태를 읽지 못하면 새 신청서를 열지 않고 다시 읽게 한다', async () => {
    api.getBff.mockImplementation(async (path: string) => (path === PATH ? ok(change('PENDING')) : fail(502)));
    render(<NicknameSection me={PERFORMER} />);
    const retry = await screen.findByRole('button', { name: /다시/ });
    expect(screen.queryByLabelText('새 닉네임')).not.toBeInTheDocument();
    server(PERFORMER);
    await userEvent.click(retry);
    expect(await screen.findByLabelText('새 닉네임')).toBeInTheDocument();
  });

  it.each([
    ['답을 못 받았지만 접수됐으면 오류 없이', '새이름', false],
    ['다른 탭에서 먼저 신청했으면 이유와 함께', '먼저낸이름', true],
  ])('%s 심사 중인 신청을 보인다', async (_, requestedNickname, explained) => {
    server(PERFORMER);
    api.postBff.mockImplementation(async () => {
      server(PERFORMER, change('PENDING', { requestedNickname }));
      return fail(409, '이미 심사 중인 닉네임 변경이 있습니다.');
    });
    render(<NicknameSection me={PERFORMER} />);
    await write('새 닉네임', '새이름', '변경 신청');
    expect(await screen.findByText(requestedNickname)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '신청 취소' })).toBeEnabled();
    expect(screen.queryAllByRole('alert')).toHaveLength(explained ? 1 : 0);
  });

  it('그 사이 인증이 회수됐으면 쓰던 이름을 남기고 바로 바꾸게 한다', async () => {
    server(PERFORMER);
    api.postBff.mockImplementation(async () => { server(MEMBER); return fail(409, '승인 없이 바로 바꿀 수 있습니다.'); });
    render(<NicknameSection me={PERFORMER} />);
    await write('새 닉네임', '새이름', '변경 신청');
    expect(await screen.findByRole('button', { name: '닉네임 변경' })).toBeInTheDocument();
    expect(screen.getByRole('textbox')).toHaveValue('새이름');
  });

  it('취소하지 못한 뒤 이름을 다시 읽지 못하면 새 신청과 옛 이름을 섞어 보이지 않는다', async () => {
    server(PERFORMER, change('PENDING'));
    render(<NicknameSection me={PERFORMER} />);
    const cancel = await screen.findByRole('button', { name: '신청 취소' });
    api.deleteBff.mockResolvedValue(fail(409, '이미 종결된 신청입니다.'));
    api.getBff.mockImplementation(async (path: string) => (path === PATH ? ok(change('APPROVED')) : fail(502)));
    await userEvent.click(cancel);
    expect(await screen.findByRole('button', { name: /다시/ })).toBeInTheDocument();
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
  });
});
