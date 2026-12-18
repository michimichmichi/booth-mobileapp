-- Run in Supabase.

insert into storage.buckets (id, name, public)
values ('profile-images', 'profile-images', true)
on conflict (id) do update set public = true;

insert into storage.buckets (id, name, public)
values ('venue-images', 'venue-images', true), ('menu-images', 'menu-images', true)
on conflict (id) do update set public = true;

drop policy if exists "authenticated can upload venue and menu images" on storage.objects;
create policy "authenticated can upload venue and menu images" on storage.objects
for insert to authenticated with check (bucket_id in ('venue-images', 'menu-images'));
drop policy if exists "public can read venue and menu images" on storage.objects;
create policy "public can read venue and menu images" on storage.objects
for select to anon, authenticated using (bucket_id in ('venue-images', 'menu-images'));
drop policy if exists "authenticated can replace venue and menu images" on storage.objects;
create policy "authenticated can replace venue and menu images" on storage.objects
for update to authenticated using (bucket_id in ('venue-images', 'menu-images')) with check (bucket_id in ('venue-images', 'menu-images'));

drop policy if exists "public can upload profile images" on storage.objects;
drop policy if exists "authenticated can upload own profile image" on storage.objects;
create policy "authenticated can upload own profile image" on storage.objects
for insert to authenticated
with check (bucket_id = 'profile-images' and (storage.foldername(name))[1] = auth.uid()::text);

drop policy if exists "public can read profile images" on storage.objects;
create policy "public can read profile images" on storage.objects
for select to anon, authenticated
using (bucket_id = 'profile-images');

drop policy if exists "public can replace profile images" on storage.objects;
drop policy if exists "authenticated can replace own profile image" on storage.objects;
create policy "authenticated can replace own profile image" on storage.objects
for update to authenticated
using (bucket_id = 'profile-images' and (storage.foldername(name))[1] = auth.uid()::text)
with check (bucket_id = 'profile-images' and (storage.foldername(name))[1] = auth.uid()::text);

create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  email text not null default '',
  full_name text not null default '',
  phone text not null default '',
  face_verified boolean not null default false,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.profiles enable row level security;

drop policy if exists "users can read their profile" on public.profiles;
create policy "users can read their profile" on public.profiles for select to authenticated using (auth.uid() = id);

drop policy if exists "users can update their profile" on public.profiles;
create policy "users can update their profile" on public.profiles for update to authenticated using (auth.uid() = id) with check (auth.uid() = id);

create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer set search_path = public
as $$
begin
  insert into public.profiles (id, email, full_name, phone)
  values (
    new.id,
    coalesce(new.email, ''),
    coalesce(new.raw_user_meta_data ->> 'full_name', ''),
    coalesce(new.raw_user_meta_data ->> 'phone', '')
  )
  on conflict (id) do update set email = excluded.email, full_name = excluded.full_name, phone = excluded.phone;
  return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
  after insert on auth.users
  for each row execute procedure public.handle_new_user();

create table if not exists public.venues (
  id text primary key,
  name text not null,
  category text not null,
  address text not null,
  distance_km double precision not null default 0,
  rating double precision not null default 0,
  review_count integer not null default 0,
  price_range text not null default '',
  operating_hours text not null default '',
  image_url text,
  amenities jsonb not null default '[]'::jsonb,
  active_booths_count integer not null default 0,
  is_verified_partner boolean not null default false,
  latitude double precision not null default 0,
  longitude double precision not null default 0,
  created_at timestamptz not null default now()
);

create table if not exists public.table_sessions (
  id text primary key,
  venue_id text not null references public.venues(id) on delete cascade,
  table_session_id text not null default '',
  table_number text not null,
  location_area text not null default '',
  title text not null default '',
  circle_type text not null default 'Available',
  host_user_id uuid references auth.users(id) on delete set null,
  host_name text not null default '',
  host_role text not null default '',
  host_initials text not null default '',
  total_seats integer not null default 4,
  filled_seats integer not null default 0,
  visibility text not null default 'PUBLIC',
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

create table if not exists public.menu_items (
  id text primary key,
  venue_id text not null references public.venues(id) on delete cascade,
  name text not null,
  category text not null default '',
  description text not null default '',
  price integer not null check (price >= 0),
  image_url text,
  is_active boolean not null default true,
  created_at timestamptz not null default now()
);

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

drop trigger if exists table_sessions_refresh_venue_count on public.table_sessions;
create trigger table_sessions_refresh_venue_count
  after insert or update or delete on public.table_sessions
  for each row execute procedure public.refresh_venue_space_count();
update public.venues v
set active_booths_count = (select count(*) from public.table_sessions s where s.venue_id = v.id and coalesce(s.host_name, '') <> '' and s.circle_type <> 'Booked' and s.closed_at is null and s.filled_seats < case when s.is_sport and s.player_limit > 0 then least(s.player_limit, s.total_seats) else s.total_seats end);

create table if not exists public.reservations (
  id text primary key,
  ticket_code text not null unique,
  venue_name text not null,
  area_name text not null,
  arrival_time text not null,
  assigned_seat text not null,
  is_paid boolean not null default false,
  total_amount integer not null default 0 check (total_amount >= 0),
  items_summary text not null default '',
  status text not null default 'ACTIVE',
  owner_id uuid references auth.users(id) on delete set null,
  venue_id text references public.venues(id) on delete set null,
  created_at timestamptz not null default now()
);

with ranked_active_reservations as (
  select id,
         row_number() over (partition by owner_id order by created_at desc, id desc) as row_number
  from public.reservations
  where owner_id is not null and status in ('ACTIVE', 'CHECKED_IN')
)
update public.reservations r
set status = 'COMPLETED'
from ranked_active_reservations d
where r.id = d.id and d.row_number > 1;

create unique index if not exists one_active_reservation_per_user
  on public.reservations (owner_id)
  where status in ('ACTIVE', 'CHECKED_IN');

create table if not exists public.reviews (
  id uuid primary key default gen_random_uuid(),
  venue_id text not null references public.venues(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  reservation_id text not null references public.reservations(id) on delete cascade,
  rating integer not null check (rating between 1 and 5),
  body text not null default '',
  tags jsonb not null default '[]'::jsonb,
  created_at timestamptz not null default now(),
  unique(user_id, reservation_id)
);

create or replace function public.refresh_venue_review_stats()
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
  set review_count = coalesce((select count(*) from public.reviews r where r.venue_id = target_venue), 0),
      rating = coalesce((select round(avg(r.rating)::numeric, 2) from public.reviews r where r.venue_id = target_venue), 0)
  where v.id = target_venue;
  if tg_op = 'DELETE' then return old; end if;
  return new;
end;
$$;

drop trigger if exists reviews_refresh_venue_stats on public.reviews;
create trigger reviews_refresh_venue_stats
  after insert or update or delete on public.reviews
  for each row execute procedure public.refresh_venue_review_stats();

create table if not exists public.communities (
  id text primary key,
  invite_code text not null unique,
  name text not null,
  venue_id text not null references public.venues(id) on delete cascade,
  venue_name text not null,
  host_name text not null,
  host_initials text not null default '',
  circle_type text not null default 'Community Circle',
  member_count integer not null default 1,
  next_session text not null default ''
);

create table if not exists public.friend_invites (
  code text primary key,
  inviter_key text not null,
  invitee_key text,
  status text not null default 'PENDING',
  created_at timestamptz not null default now(),
  accepted_at timestamptz
);

create table if not exists public.friendships (
  id uuid primary key default gen_random_uuid(),
  user_a text not null,
  user_b text not null,
  status text not null default 'ACCEPTED',
  created_at timestamptz not null default now(),
  unique(user_a, user_b)
);

create table if not exists public.community_members (
  community_id text not null references public.communities(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  joined_at timestamptz not null default now(),
  primary key (community_id, user_id)
);

create table if not exists public.merchant_accounts (
  user_id uuid primary key references auth.users(id) on delete cascade,
  venue_id text not null references public.venues(id) on delete cascade,
  business_type text not null default 'RESTAURANT' check (business_type in ('RESTAURANT', 'SPORTS')),
  role text not null default 'manager',
  created_at timestamptz not null default now()
);

drop policy if exists "authenticated can upload venue and menu images" on storage.objects;
create policy "authenticated can upload venue and menu images" on storage.objects
for insert to authenticated with check (
  bucket_id in ('venue-images', 'menu-images') and
  exists (select 1 from public.merchant_accounts m where m.user_id = auth.uid() and m.venue_id = (storage.foldername(name))[1])
);
drop policy if exists "authenticated can replace venue and menu images" on storage.objects;
create policy "authenticated can replace venue and menu images" on storage.objects
for update to authenticated
using (bucket_id in ('venue-images', 'menu-images') and exists (select 1 from public.merchant_accounts m where m.user_id = auth.uid() and m.venue_id = (storage.foldername(name))[1]))
with check (bucket_id in ('venue-images', 'menu-images') and exists (select 1 from public.merchant_accounts m where m.user_id = auth.uid() and m.venue_id = (storage.foldername(name))[1]));

create or replace function public.refresh_community_member_count()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  target_community text;
begin
  if tg_op = 'DELETE' then target_community := old.community_id; else target_community := new.community_id; end if;
  update public.communities c
  set member_count = (select count(*) from public.community_members m where m.community_id = target_community)
  where c.id = target_community;
  if tg_op = 'DELETE' then return old; end if;
  return new;
end;
$$;

drop trigger if exists community_members_refresh_count on public.community_members;
create trigger community_members_refresh_count
  after insert or delete on public.community_members
  for each row execute procedure public.refresh_community_member_count();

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
    on conflict (id) do update set invite_code = excluded.invite_code, name = excluded.name,
      venue_id = excluded.venue_id, venue_name = excluded.venue_name,
      host_name = excluded.host_name, host_initials = excluded.host_initials,
      circle_type = excluded.circle_type, member_count = 1, next_session = excluded.next_session;
    insert into public.community_members (community_id, user_id)
    values (community_id, new.host_user_id)
    on conflict do nothing;
    end if;
  end if;
  return new;
end;
$$;

drop trigger if exists table_sessions_create_community on public.table_sessions;
create trigger table_sessions_create_community
  after insert or update of host_user_id on public.table_sessions
  for each row execute procedure public.create_community_for_hosted_table();

create or replace function public.claim_next_merchant_venue()
returns text
language plpgsql
security definer
set search_path = public
as $$
declare
  chosen_venue text;
begin
  if auth.uid() is null then
    raise exception 'authentication required';
  end if;
  select v.id into chosen_venue
  from public.venues v
  where not exists (select 1 from public.merchant_accounts m where m.venue_id = v.id)
  order by v.id
  limit 1;
  if chosen_venue is null then
    raise exception 'no unassigned merchant branches';
  end if;
  insert into public.merchant_accounts (user_id, venue_id, role)
  values (auth.uid(), chosen_venue, 'manager')
  on conflict (user_id) do update set venue_id = excluded.venue_id;
  return chosen_venue;
end;
$$;

create or replace function public.create_merchant_venue(venue_name text, venue_business_type text default 'RESTAURANT')
returns text
language plpgsql
security definer
set search_path = public
as $$
declare
  new_id text;
begin
  if auth.uid() is null then raise exception 'authentication required'; end if;
  new_id := regexp_replace(lower(trim(venue_name)), '[^a-z0-9]+', '-', 'g') || '-' || left(replace(auth.uid()::text, '-', ''), 8);
  insert into public.venues (id, name, category, address, operating_hours, price_range, amenities, is_verified_partner)
  values (new_id, trim(venue_name), '', '', '', '', '[]'::jsonb, false)
  on conflict (id) do nothing;
  insert into public.merchant_accounts (user_id, venue_id, business_type, role)
  values (auth.uid(), new_id, case when venue_business_type = 'SPORTS' then 'SPORTS' else 'RESTAURANT' end, 'manager')
  on conflict (user_id) do update set venue_id = excluded.venue_id;
  return new_id;
end;
$$;

create or replace function public.book_table_session(p_session_id text, p_seat_number integer, p_guest_name text, p_guest_initials text)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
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
        'is_host', coalesce(host_name, '') = '', 'seat_number', p_seat_number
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

alter table public.reservations add column if not exists status text not null default 'ACTIVE';
alter table public.reservations add column if not exists owner_id uuid references auth.users(id) on delete set null;
alter table public.reservations add column if not exists venue_id text references public.venues(id) on delete set null;
alter table public.profiles add column if not exists email text not null default '';
alter table public.profiles add column if not exists avatar_url text;
alter table public.communities add column if not exists table_session_id text not null default '';
alter table public.table_sessions add column if not exists host_user_id uuid references auth.users(id) on delete set null;
alter table public.table_sessions add column if not exists visibility text not null default 'PUBLIC';
alter table public.table_sessions add column if not exists description text not null default '';
alter table public.table_sessions add column if not exists opened_at timestamptz;
alter table public.table_sessions add column if not exists closed_at timestamptz;
alter table public.table_sessions add column if not exists is_sport boolean not null default false;
alter table public.table_sessions add column if not exists court_price integer not null default 0 check (court_price >= 0);
alter table public.table_sessions add column if not exists player_limit integer not null default 0 check (player_limit >= 0);

alter table public.venues enable row level security;
alter table public.table_sessions enable row level security;
alter table public.menu_items enable row level security;
alter table public.reservations enable row level security;
alter table public.reviews enable row level security;
alter table public.communities enable row level security;
alter table public.friend_invites enable row level security;
alter table public.friendships enable row level security;
alter table public.merchant_accounts enable row level security;
alter table public.community_members enable row level security;

drop policy if exists "users and venue merchants can read profiles" on public.profiles;
create policy "users and venue merchants can read profiles" on public.profiles
  for select to authenticated using (
    id = auth.uid()
    or exists (
      select 1
      from public.reservations r
      join public.merchant_accounts m on m.venue_id = r.venue_id and m.user_id = auth.uid()
      where r.owner_id = profiles.id
    )
  );

drop policy if exists "friends can read profiles" on public.profiles;
create policy "friends can read profiles" on public.profiles
  for select to authenticated using (
    exists (
      select 1 from public.friendships f
      where f.status = 'ACCEPTED'
        and ((f.user_a = auth.uid()::text and f.user_b = profiles.id::text)
          or (f.user_b = auth.uid()::text and f.user_a = profiles.id::text))
    )
  );

drop policy if exists "public can read venues" on public.venues;
create policy "public can read venues" on public.venues for select to anon, authenticated using (true);
drop policy if exists "merchants can update own venue" on public.venues;
create policy "merchants can update own venue" on public.venues for update to authenticated
  using (exists (select 1 from public.merchant_accounts m where m.user_id = auth.uid() and m.venue_id = venues.id))
  with check (exists (select 1 from public.merchant_accounts m where m.user_id = auth.uid() and m.venue_id = venues.id));

drop policy if exists "public can read table sessions" on public.table_sessions;
drop policy if exists "public can read hosted tables" on public.table_sessions;
create policy "public can read hosted tables" on public.table_sessions for select to anon, authenticated
  using ((closed_at is null and circle_type <> 'Booked'
      and filled_seats < case when is_sport and player_limit > 0 then least(player_limit, total_seats) else total_seats end)
    or exists (select 1 from public.merchant_accounts m where m.user_id = auth.uid() and m.venue_id = table_sessions.venue_id));

drop policy if exists "public can create table sessions" on public.table_sessions;
drop policy if exists "authenticated can create table sessions" on public.table_sessions;
create policy "authenticated can create table sessions" on public.table_sessions for insert to authenticated
  with check (exists (select 1 from public.merchant_accounts m where m.user_id = auth.uid() and m.venue_id = table_sessions.venue_id));

drop policy if exists "public can update table sessions" on public.table_sessions;
drop policy if exists "authenticated can update table sessions" on public.table_sessions;
create policy "authenticated can update table sessions" on public.table_sessions for update to authenticated
  using (
    exists (select 1 from public.merchant_accounts m where m.user_id = auth.uid() and m.venue_id = table_sessions.venue_id)
    or table_sessions.host_user_id = auth.uid()
  )
  with check (
    exists (select 1 from public.merchant_accounts m where m.user_id = auth.uid() and m.venue_id = table_sessions.venue_id)
    or table_sessions.host_user_id = auth.uid()
    or (table_sessions.circle_type = 'Available' and table_sessions.host_user_id is null)
  );

drop policy if exists "public can read active menu items" on public.menu_items;
create policy "public can read active menu items" on public.menu_items for select to anon, authenticated using (is_active = true);
drop policy if exists "authenticated can manage menu items" on public.menu_items;
create policy "authenticated can manage menu items" on public.menu_items for all to authenticated
  using (exists (select 1 from public.merchant_accounts m where m.user_id = auth.uid() and m.venue_id = menu_items.venue_id))
  with check (exists (select 1 from public.merchant_accounts m where m.user_id = auth.uid() and m.venue_id = menu_items.venue_id));

drop policy if exists "public can create reservations" on public.reservations;
drop policy if exists "authenticated can create reservations" on public.reservations;
create policy "authenticated can create reservations" on public.reservations for insert to authenticated with check (owner_id = auth.uid());

drop policy if exists "public can read reservations" on public.reservations;
drop policy if exists "authenticated can read reservations" on public.reservations;
create policy "authenticated can read reservations" on public.reservations for select to authenticated
  using (owner_id = auth.uid() or exists (select 1 from public.merchant_accounts m where m.user_id = auth.uid() and m.venue_id = reservations.venue_id));
drop policy if exists "merchant can update reservations" on public.reservations;
create policy "merchant can update reservations" on public.reservations for update to authenticated
  using (exists (select 1 from public.merchant_accounts m where m.user_id = auth.uid() and m.venue_id = reservations.venue_id))
  with check (exists (select 1 from public.merchant_accounts m where m.user_id = auth.uid() and m.venue_id = reservations.venue_id));
drop policy if exists "owners can update own reservations" on public.reservations;
create policy "owners can update own reservations" on public.reservations for update to authenticated
  using (owner_id = auth.uid()) with check (owner_id = auth.uid());

drop policy if exists "public can read reviews" on public.reviews;
create policy "public can read reviews" on public.reviews for select to anon, authenticated using (true);
drop policy if exists "users can create own reviews" on public.reviews;
create policy "users can create own reviews" on public.reviews for insert to authenticated
  with check (user_id = auth.uid() and exists (
    select 1 from public.reservations r
    where r.id = reviews.reservation_id and r.owner_id = auth.uid() and r.venue_id = reviews.venue_id
  ));
drop policy if exists "users can update own reviews" on public.reviews;
create policy "users can update own reviews" on public.reviews for update to authenticated
  using (user_id = auth.uid())
  with check (user_id = auth.uid() and exists (
    select 1 from public.reservations r
    where r.id = reviews.reservation_id and r.owner_id = auth.uid() and r.venue_id = reviews.venue_id
  ));

drop policy if exists "public can read communities" on public.communities;
create policy "public can read communities" on public.communities for select to anon, authenticated using (true);

drop policy if exists "public can create friend invites" on public.friend_invites;
drop policy if exists "authenticated can create friend invites" on public.friend_invites;
create policy "authenticated can create friend invites" on public.friend_invites for insert to authenticated
  with check (inviter_key = auth.uid()::text);

drop policy if exists "public can read friend invites" on public.friend_invites;
drop policy if exists "authenticated can read friend invites" on public.friend_invites;
create policy "authenticated can read friend invites" on public.friend_invites for select to authenticated using (auth.uid() is not null);
drop policy if exists "public can accept friend invites" on public.friend_invites;
drop policy if exists "authenticated can accept friend invites" on public.friend_invites;
create policy "authenticated can accept friend invites" on public.friend_invites
  for update to authenticated using (status = 'PENDING') with check (status = 'ACCEPTED' and invitee_key = auth.uid()::text);
drop policy if exists "users can create friendships" on public.friendships;
create policy "users can create friendships" on public.friendships for insert to authenticated
  with check (user_a = auth.uid()::text or user_b = auth.uid()::text);
drop policy if exists "users can read friendships" on public.friendships;
create policy "users can read friendships" on public.friendships for select to authenticated
  using (user_a = auth.uid()::text or user_b = auth.uid()::text);
drop policy if exists "merchants can manage own account" on public.merchant_accounts;
drop policy if exists "merchants can read own account" on public.merchant_accounts;
create policy "merchants can read own account" on public.merchant_accounts
  for select to authenticated using (user_id = auth.uid());
drop policy if exists "users can manage own community memberships" on public.community_members;
create policy "users can manage own community memberships" on public.community_members for all to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());

grant select on public.venues, public.table_sessions, public.menu_items to anon, authenticated;
grant update on public.venues to authenticated;
grant insert, update on public.menu_items to authenticated;
grant select, update on public.profiles to authenticated;
grant insert, update on public.table_sessions to authenticated;
grant select, insert, update on public.reservations to authenticated;
grant select, insert, update on public.reviews to authenticated;
grant select on public.reviews to anon;
grant select on public.communities to anon, authenticated;
grant select, insert, update on public.friend_invites to authenticated;
grant select, insert on public.friendships to authenticated;
grant select on public.merchant_accounts to authenticated;
grant select, insert, delete on public.community_members to authenticated;
grant execute on function public.claim_next_merchant_venue() to authenticated;
grant execute on function public.create_merchant_venue(text, text) to authenticated;
grant execute on function public.book_table_session(text, integer, text, text) to authenticated;

create or replace function public.get_my_merchant_account()
returns table(venue_id text, business_type text)
language sql
security definer
set search_path = public
as $$
  select m.venue_id, m.business_type
  from public.merchant_accounts m
  where m.user_id = auth.uid()
  limit 1;
$$;

revoke all on function public.get_my_merchant_account() from public;
grant execute on function public.get_my_merchant_account() to authenticated;

-- Add real venues through the dashboard.


