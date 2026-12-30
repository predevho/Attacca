import { useState } from 'react';
import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { EvidenceUrlsInput } from '@/components/verification/EvidenceUrlsInput';

describe('EvidenceUrlsInput', () => {
  it('링크 추가 클릭 시 빈 항목이 추가된다', () => {
    const onChange = vi.fn();
    render(<EvidenceUrlsInput urls={[]} onChange={onChange} />);
    fireEvent.click(screen.getByRole('button', { name: '+ 링크 추가' }));
    expect(onChange).toHaveBeenCalledWith(['']);
  });

  it('입력 변경 시 해당 인덱스만 갱신', () => {
    const onChange = vi.fn();
    render(<EvidenceUrlsInput urls={['a', 'b']} onChange={onChange} />);
    fireEvent.change(screen.getByRole('textbox', { name: '활동 링크 2' }), { target: { value: 'B' } });
    expect(onChange).toHaveBeenCalledWith(['a', 'B']);
  });

  it('삭제 클릭 시 해당 항목 제거', () => {
    const onChange = vi.fn();
    render(<EvidenceUrlsInput urls={['a', 'b']} onChange={onChange} />);
    fireEvent.click(screen.getByRole('button', { name: '활동 링크 1 삭제' }));
    expect(onChange).toHaveBeenCalledWith(['b']);
  });

  it('10개면 링크 추가 버튼 비활성', () => {
    render(<EvidenceUrlsInput urls={Array(10).fill('x')} onChange={() => {}} />);
    expect(screen.getByRole('button', { name: '+ 링크 추가' })).toBeDisabled();
  });

  it('칸을 더하거나 지우면 다음에 쓸 칸으로 초점이 간다', () => {
    function Form() {
      const [urls, setUrls] = useState(['a']);
      return <EvidenceUrlsInput urls={urls} onChange={setUrls} />;
    }
    render(<Form />);
    fireEvent.click(screen.getByRole('button', { name: '+ 링크 추가' }));
    expect(screen.getByRole('textbox', { name: '활동 링크 2' })).toHaveFocus();
    fireEvent.click(screen.getByRole('button', { name: '활동 링크 2 삭제' }));
    expect(screen.getByRole('textbox', { name: '활동 링크 1' })).toHaveFocus();
    fireEvent.click(screen.getByRole('button', { name: '활동 링크 1 삭제' }));
    expect(screen.getByRole('button', { name: '+ 링크 추가' })).toHaveFocus();
  });
});
