-- Run once after the table_sessions schema is installed.
-- Each member now carries the authenticated user id, allowing one seat per user
-- in a single open table session.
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
  current_members jsonb;
begin
  if auth.uid() is null then raise exception 'authentication required'; end if;

  select coalesce(members, '[]'::jsonb)
    into current_members
  from public.table_sessions
  where id = p_session_id
  for update;

  if current_members is null then return false; end if;

  if exists (
    select 1
    from jsonb_array_elements(current_members) member
    where member->>'user_id' = auth.uid()::text
  ) then
    return false;
  end if;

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
      members = current_members || jsonb_build_array(jsonb_build_object(
        'name', p_guest_name,
        'initials', p_guest_initials,
        'is_host', coalesce(host_name, '') = '',
        'seat_number', p_seat_number,
        'user_id', auth.uid()::text,
        'payment_status', 'PENDING'
      ))
  where id = p_session_id
    and closed_at is null
    and circle_type <> 'Booked'
    and filled_seats < case when is_sport and player_limit > 0 then least(player_limit, total_seats) else total_seats end
    and p_seat_number between 1 and case when is_sport and player_limit > 0 then least(player_limit, total_seats) else total_seats end
    and not exists (
      select 1 from jsonb_array_elements(current_members) member
      where (member->>'seat_number')::integer = p_seat_number
    );
  return found;
end;
$$;

grant execute on function public.book_table_session(text, integer, text, text) to authenticated;
