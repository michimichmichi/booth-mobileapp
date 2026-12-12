-- DESTRUCTIVE: removes all BOOTH application data from this Supabase project.
-- Run this only in the intended project. It does not delete the Auth users;
-- remove those separately from Authentication > Users. Storage files must be
-- removed from Storage > Files because Supabase blocks direct SQL deletes there.

begin;

truncate table
  public.profiles,
  public.community_members,
  public.friendships,
  public.friend_invites,
  public.communities,
  public.reservations,
  public.menu_items,
  public.table_sessions,
  public.merchant_accounts,
  public.venues
restart identity cascade;

commit;
