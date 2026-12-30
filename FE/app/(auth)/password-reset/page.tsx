import { PasswordResetForm } from './PasswordResetForm';

export default async function PasswordResetPage({ searchParams }: { searchParams: Promise<{ next?: string }> }) {
  const { next } = await searchParams;
  return <PasswordResetForm next={next ?? null} />;
}
