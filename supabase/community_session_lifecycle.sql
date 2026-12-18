-- Keep ended communities after a host ends a session.

create or replace function public.create_community_for_hosted_table()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  community_id text := 'community-' || new.id;
  invite_code text := 'BTH-' || upper(substr(md5(new.id || clock_timestamp()::text), 1, 8));
begin
  if tg_op = 'UPDATE' and new.host_user_id is null and old.host_user_id is not null then
    update public.communities
    set invite_code = '', circle_type = 'Ended', next_session = 'Ended',
        host_name = old.host_name, host_initials = old.host_initials
    where table_session_id = new.id;
    return new;
  end if;

  if new.host_user_id is not null then
    if tg_op = 'INSERT' or old.host_user_id is null then
      delete from public.community_members cm
      using public.communities c
      where cm.community_id = c.id and c.table_session_id = new.id;

      insert into public.communities (id, invite_code, name, venue_id, venue_name, host_name, host_initials, circle_type, member_count, next_session, table_session_id)
      select community_id, invite_code, coalesce(nullif(new.title, ''), 'Open table at ' || v.name), v.id, v.name,
             new.host_name, new.host_initials, coalesce(nullif(new.circle_type, ''), 'Community Circle'), 1, '', new.id
      from public.venues v where v.id = new.venue_id
      on conflict (id) do update set
        invite_code = excluded.invite_code,
        name = excluded.name,
        venue_id = excluded.venue_id,
        venue_name = excluded.venue_name,
        host_name = excluded.host_name,
        host_initials = excluded.host_initials,
        circle_type = excluded.circle_type,
        member_count = 1,
        next_session = excluded.next_session;

      insert into public.community_members (community_id, user_id)
      values (community_id, new.host_user_id)
      on conflict do nothing;
    end if;
  end if;
  return new;
end;
$$;
