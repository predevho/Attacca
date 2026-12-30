/** 폼에서 `data-field`가 붙은 칸으로 초점을 옮긴다. 확인할 칸을 바로 고칠 수 있게 한다. */
export function focusField(form: HTMLElement | null, field: string | undefined) {
  if (field) form?.querySelector<HTMLElement>(`[data-field="${field}"]`)?.focus();
}
