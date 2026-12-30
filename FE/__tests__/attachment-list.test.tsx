import { fireEvent, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, test } from 'vitest';
import { AttachmentList } from '@/components/files/AttachmentList';

const image = (id: number) => ({ id, originalName: `score${id}.png`, contentType: 'image/png', size: 2048, url: `https://files.example/${id}.png` });
const resume = { id: 9, originalName: 'resume.pdf', contentType: 'application/pdf', size: 4096, url: 'https://files.example/resume.pdf' };

describe('AttachmentList', () => {
  test('사진은 미리 보이고 문서는 새 창 링크로 연다', () => {
    render(<AttachmentList attachments={[image(1), resume]} />);
    expect(screen.getByRole('img', { name: 'score1.png' })).toHaveAttribute('src', 'https://files.example/1.png');
    expect(screen.getByRole('link', { name: /resume\.pdf\s*\(새 창\)/ })).toHaveAttribute('href', 'https://files.example/resume.pdf');
  });

  test('첨부가 없으면 아무것도 그리지 않는다', () => {
    expect(render(<AttachmentList />).container).toBeEmptyDOMElement();
  });
});

describe('사진 크게 보기', () => {
  const open = (name: string) => fireEvent.click(screen.getByRole('button', { name: `${name} 크게 보기` }));
  const dialog = () => screen.queryByRole('dialog', { name: '사진 보기' });

  test('키보드로 끝까지 넘겨도 초점이 남아 방향키로 돌아올 수 있다', async () => {
    const user = userEvent.setup();
    render(<AttachmentList attachments={[image(1), image(2)]} />);
    open('score1.png');
    const next = screen.getByRole('button', { name: '다음' });
    next.focus();
    await user.keyboard('{Enter}');
    expect(screen.getByText('2 / 2')).toBeInTheDocument();
    expect(next).toHaveFocus();
    await user.keyboard('{Enter}');
    expect(screen.getByText('2 / 2')).toBeInTheDocument();
    await user.keyboard('{ArrowLeft}');
    expect(screen.getByText('1 / 2')).toBeInTheDocument();
  });

  test('누른 사진부터 열고, 단추와 방향키로 넘기며 끝에서 멈춘다', () => {
    render(<AttachmentList attachments={[image(1), image(2), resume, image(3)]} />);
    open('score2.png');
    expect(screen.getByText('2 / 3')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: '다음' }));
    expect(screen.getByText('3 / 3')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '다음' })).toHaveAttribute('aria-disabled', 'true');
    fireEvent.keyDown(dialog()!, { key: 'ArrowRight' });
    expect(screen.getByText('3 / 3')).toBeInTheDocument();
    fireEvent.keyDown(dialog()!, { key: 'ArrowLeft' });
    fireEvent.keyDown(dialog()!, { key: 'ArrowLeft' });
    expect(screen.getByText('1 / 3')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '이전' })).toHaveAttribute('aria-disabled', 'true');
  });

  test('닫기 단추와 빈 곳은 닫고, 사진을 누르면 닫지 않는다', () => {
    render(<AttachmentList attachments={[image(1)]} />);
    open('score1.png');
    expect(screen.queryByRole('button', { name: '다음' })).not.toBeInTheDocument();
    fireEvent.click(dialog()!.querySelector('img')!);
    expect(dialog()).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: '닫기' }));
    expect(dialog()).not.toBeInTheDocument();
    open('score1.png');
    fireEvent.click(dialog()!);
    expect(dialog()).not.toBeInTheDocument();
  });
});
