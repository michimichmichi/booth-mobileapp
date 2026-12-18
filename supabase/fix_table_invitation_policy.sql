-- Run once in Supabase.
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
