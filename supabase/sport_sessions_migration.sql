-- Run once in Supabase after the existing schema.
-- Merchants own court_price; the customer who opens a sports session owns player_limit.

alter table public.table_sessions
  add column if not exists is_sport boolean not null default false,
  add column if not exists court_price integer not null default 0 check (court_price >= 0),
  add column if not exists player_limit integer not null default 0 check (player_limit >= 0);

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
        case when is_sport and player_limit > 0 then player_limit else total_seats end,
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
        'is_host', coalesce(host_name, '') = '', 'seat_number', p_seat_number
      ))
  where id = p_session_id
    and closed_at is null
    and circle_type <> 'Booked'
    and filled_seats < case when is_sport and player_limit > 0 then player_limit else total_seats end
    and p_seat_number between 1 and case when is_sport and player_limit > 0 then player_limit else total_seats end
    and not exists (
      select 1 from jsonb_array_elements(coalesce(members, '[]'::jsonb)) member
      where (member->>'seat_number')::integer = p_seat_number
    );
  return found;
end;
$$;

grant execute on function public.book_table_session(text, integer, text, text) to authenticated;
