-- Run once in Supabase after the existing schema.
-- Merchants own court_price; the customer who opens a sports session owns player_limit.

alter table public.table_sessions
  add column if not exists is_sport boolean not null default false,
  add column if not exists court_price integer not null default 0 check (court_price >= 0),
  add column if not exists player_limit integer not null default 0 check (player_limit >= 0),
  add column if not exists pricing_mode text not null default 'PER_HOUR' check (pricing_mode in ('PER_HOUR', 'PER_PERSON')),
  add column if not exists availability_start text not null default '',
  add column if not exists availability_end text not null default '';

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
declare
  v_limit integer;
begin
  if auth.uid() is null then raise exception 'authentication required'; end if;

  update public.table_sessions
  set filled_seats = least(
        case when is_sport and player_limit > 0 then least(player_limit, total_seats) else total_seats end,
        filled_seats + 1
      ),
      circle_type = case when circle_type = 'Available' then 'Active Circle' else circle_type end,
      host_user_id = case when host_user_id is null then auth.uid() else host_user_id end,
      host_name = case when coalesce(host_name, '') = '' then p_guest_name else host_name end,
      host_initials = case when coalesce(host_name, '') = '' then p_guest_initials else host_initials end,
      host_role = case when coalesce(host_name, '') = '' then 'Table host' else host_role end,
      opened_at = coalesce(opened_at, now()),
      members = coalesce(members, '[]'::jsonb) || jsonb_build_array(jsonb_build_object(
        'name', p_guest_name, 'initials', p_guest_initials,
        'is_host', coalesce(host_name, '') = '', 'seat_number', p_seat_number,
        'payment_status', 'PENDING'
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

create or replace function public.refresh_venue_space_count()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  target_venue text;
begin
  if tg_op = 'DELETE' then target_venue := old.venue_id; else target_venue := new.venue_id; end if;
  update public.venues v
  set active_booths_count = (select count(*) from public.table_sessions s where s.venue_id = target_venue and coalesce(s.host_name, '') <> '' and s.circle_type <> 'Booked' and s.closed_at is null and s.filled_seats < case when s.is_sport and s.player_limit > 0 then least(s.player_limit, s.total_seats) else s.total_seats end)
  where v.id = target_venue;
  if tg_op = 'DELETE' then return old; end if;
  return new;
end;
$$;

drop policy if exists "public can read hosted tables" on public.table_sessions;
create policy "public can read hosted tables" on public.table_sessions for select to anon, authenticated
  using ((closed_at is null and circle_type <> 'Booked'
      and filled_seats < case when is_sport and player_limit > 0 then least(player_limit, total_seats) else total_seats end)
    or exists (select 1 from public.merchant_accounts m where m.user_id = auth.uid() and m.venue_id = table_sessions.venue_id));
