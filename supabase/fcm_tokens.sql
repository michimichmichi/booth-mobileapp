-- Run once in Supabase.
create table if not exists public.user_device_tokens (
  user_id uuid not null references auth.users(id) on delete cascade,
  token text primary key,
  platform text not null default 'android',
  updated_at timestamptz not null default now()
);

alter table public.user_device_tokens enable row level security;

drop policy if exists "users manage their device tokens" on public.user_device_tokens;
create policy "users manage their device tokens" on public.user_device_tokens
for all to authenticated
using (user_id = auth.uid())
with check (user_id = auth.uid());

grant select, insert, update, delete on public.user_device_tokens to authenticated;
