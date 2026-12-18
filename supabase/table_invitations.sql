-- Run once in Supabase.
create table if not exists public.table_invitations (
  id uuid primary key default gen_random_uuid(),
  inviter_id uuid not null references auth.users(id) on delete cascade,
  invitee_id uuid not null references auth.users(id) on delete cascade,
  table_session_id text not null references public.table_sessions(id) on delete cascade,
  venue_id text not null references public.venues(id) on delete cascade,
  venue_name text not null default '',
  table_label text not null default '',
  host_name text not null default '',
  host_initials text not null default '',
  status text not null default 'PENDING' check (status in ('PENDING', 'ACCEPTED', 'DECLINED')),
  created_at timestamptz not null default now(),
  responded_at timestamptz,
  check (inviter_id <> invitee_id)
);

create unique index if not exists table_invitations_one_pending
  on public.table_invitations (inviter_id, invitee_id, table_session_id)
  where status = 'PENDING';

alter table public.table_invitations enable row level security;

create or replace function public.can_create_table_invitation(
  p_invitee_id uuid,
  p_table_session_id text,
  p_inviter_id uuid
)
returns boolean
language sql
security definer
set search_path = public
as $$
  select p_inviter_id = auth.uid()
    and p_invitee_id <> p_inviter_id
    and exists (
      select 1
      from public.friendships f
      where f.status = 'ACCEPTED'
        and ((f.user_a = p_inviter_id::text and f.user_b = p_invitee_id::text)
          or (f.user_b = p_inviter_id::text and f.user_a = p_invitee_id::text))
    )
    and exists (
      select 1
      from public.table_sessions s
      where s.id = p_table_session_id
        and s.host_user_id = p_inviter_id
        and s.closed_at is null
    );
$$;

revoke all on function public.can_create_table_invitation(uuid, text, uuid) from public;
grant execute on function public.can_create_table_invitation(uuid, text, uuid) to authenticated;

drop policy if exists "friends can create table invitations" on public.table_invitations;
create policy "friends can create table invitations" on public.table_invitations
for insert to authenticated
with check (
  public.can_create_table_invitation(invitee_id, table_session_id, inviter_id)
);

drop policy if exists "users can read their table invitations" on public.table_invitations;
create policy "users can read their table invitations" on public.table_invitations
for select to authenticated
using (inviter_id = auth.uid() or invitee_id = auth.uid());

drop policy if exists "invitees can respond to table invitations" on public.table_invitations;
create policy "invitees can respond to table invitations" on public.table_invitations
for update to authenticated
using (invitee_id = auth.uid() and status = 'PENDING')
with check (invitee_id = auth.uid() and status in ('ACCEPTED', 'DECLINED'));

grant select, insert, update on public.table_invitations to authenticated;
