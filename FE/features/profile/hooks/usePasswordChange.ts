import { useRef, useState, type FormEvent } from 'react';
import { changePassword } from '@/features/profile/api/profileApi';
import type { AccountLock } from '@/features/profile/model/accountLock';
import { validatePasswordChange, type PasswordChangeForm } from '@/lib/auth/passwordChangeValidation';
import { failureMessage } from '@/lib/failureMessage';
import { focusField } from '@/lib/focusField';

const EMPTY_FORM: PasswordChangeForm = { currentPassword: '', newPassword: '', newPasswordConfirm: '' };

export function usePasswordChange({ locked, setLocked }: AccountLock, onChanged?: () => void) {
  const formRef = useRef<HTMLFormElement | null>(null);
  const [form, setForm] = useState<PasswordChangeForm>(EMPTY_FORM);
  const [touched, setTouched] = useState<Partial<Record<keyof PasswordChangeForm, boolean>>>({});
  const [submitted, setSubmitted] = useState(false);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [done, setDone] = useState(false);
  const errors = validatePasswordChange(form);

  function setField(key: keyof PasswordChangeForm, value: string) {
    setForm((current) => ({ ...current, [key]: value }));
    setDone(false);
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (locked) return;
    setSubmitted(true);
    setError(null);
    setDone(false);
    const [firstInvalid] = Object.keys(errors);
    if (firstInvalid) { focusField(formRef.current, firstInvalid); return; }

    setPending(true);
    setLocked(true);
    const response = await changePassword({ currentPassword: form.currentPassword, newPassword: form.newPassword });
    setPending(false);
    setLocked(false);
    if (response.ok) {
      setForm(EMPTY_FORM);
      setTouched({});
      setSubmitted(false);
      setDone(true);
      onChanged?.();
    } else {
      setError(failureMessage(response, '비밀번호를 바꾸지 못했습니다. 다시 시도해 주세요.'));
    }
  }

  return {
    formRef, form, pending, error, done, setField, submit,
    errorOf: (key: keyof PasswordChangeForm) => (submitted || touched[key] ? errors[key] : undefined),
    touch: (key: keyof PasswordChangeForm) => setTouched((current) => ({ ...current, [key]: true })),
  };
}
