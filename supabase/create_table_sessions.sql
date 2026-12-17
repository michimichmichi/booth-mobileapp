-- Run this after manually deleting public.table_sessions.
-- Requires public.venues and public.merchant_accounts to already exist.

begin;

create table public.table_sessions (
  id text primary key,
  venue_id text not null references public.venues(id) on delete cascade,
  table_number text not null,
  location_area text not null default '',
  title text not null default '',
  circle_type text not null default 'Available',
  host_user_id uuid references auth.users(id) on delete set null,
  host_name text not null default '',
  host_role text not null default '',
  host_initials text not null default '',
  total_seats integer not null default 4 check (total_seats > 0),
  filled_seats integer not null default 0 check (filled_seats >= 0),
  visibility text not null default 'PUBLIC' check (visibility in ('PUBLIC', 'INVITE_ONLY')),
  description text not null default '',
  tags jsonb not null default '[]'::jsonb,
  members jsonb not null default '[]'::jsonb,
  opened_at timestamptz,
  closed_at timestamptz,
  is_sport boolean not null default false,
  court_price integer not null default 0 check (court_price >= 0),
  player_limit integer not null default 0 check (player_limit >= 0),
  created_at timestamptz not null default now()
);

alter table public.table_sessions enable row level security;

drop policy if exists "public can read hosted tables" on public.table_sessions;
create policy "public can read hosted tables" on public.table_sessions
for select to anon, authenticated
using (
  (closed_at is null and circle_type <> 'Booked' and filled_seats < total_seats)
  or exists (
    select 1 from public.merchant_accounts m
    where m.user_id = auth.uid() and m.venue_id = table_sessions.venue_id
  )
);

drop policy if exists "merchants can manage venue spaces" on public.table_sessions;
create policy "merchants can manage venue spaces" on public.table_sessions
for all to authenticated
using (exists (
  select 1 from public.merchant_accounts m
  where m.user_id = auth.uid() and m.venue_id = table_sessions.venue_id
))
with check (exists (
  select 1 from public.merchant_accounts m
  where m.user_id = auth.uid() and m.venue_id = table_sessions.venue_id
));

drop policy if exists "authenticated can update table sessions" on public.table_sessions;
create policy "authenticated can update table sessions" on public.table_sessions
  for update to authenticated
  using (exists (select 1 from public.merchant_accounts m where m.user_id = auth.uid() and m.venue_id = table_sessions.venue_id) or table_sessions.host_user_id = auth.uid())
  with check (exists (select 1 from public.merchant_accounts m where m.user_id = auth.uid() and m.venue_id = table_sessions.venue_id) or table_sessions.host_user_id = auth.uid() or (table_sessions.circle_type = 'Available' and table_sessions.host_user_id is null));

grant select on public.table_sessions to anon, authenticated;
grant insert, update, delete on public.table_sessions to authenticated;

create or replace function public.book_table_session(
  p_session_id text,
  p_seat_number integer,
  p_guest_name text,
  p_guest_initials text
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
begin
  if auth.uid() is null then
    raise exception 'authentication required';
  end if;

  update public.table_sessions
  set filled_seats = least(case when is_sport and player_limit > 0 then least(player_limit, total_seats) else total_seats end, filled_seats + 1),
      circle_type = case when circle_type = 'Available' then 'Active Circle' else circle_type end,
      host_user_id = case when host_user_id is null then auth.uid() else host_user_id end,
      host_name = case when coalesce(host_name, '') = '' then p_guest_name else host_name end,
      host_initials = case when coalesce(host_name, '') = '' then p_guest_initials else host_initials end,
      host_role = case when coalesce(host_name, '') = '' then 'Table host' else host_role end,
      opened_at = coalesce(opened_at, now()),
      members = coalesce(members, '[]'::jsonb) || jsonb_build_array(jsonb_build_object(
        'name', p_guest_name,
        'initials', p_guest_initials,
        'is_host', coalesce(host_name, '') = '',
        'seat_number', p_seat_number
      ))
  where id = p_session_id
    and closed_at is null
    and circle_type <> 'Booked'
    and filled_seats < case when is_sport and player_limit > 0 then least(player_limit, total_seats) else total_seats end
    and p_seat_number between 1 and case when is_sport and player_limit > 0 then least(player_limit, total_seats) else total_seats end
    and not exists (
      select 1 from jsonb_array_elements(coalesce(members, '[]'::jsonb)) member
      where (member->>'seat_number')::integer = p_seat_number
    );

  return found;
end;
$$;

grant execute on function public.book_table_session(text, integer, text, text) to authenticated;

commit;
