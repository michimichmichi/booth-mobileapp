-- DESTRUCTIVE: clears all BOOTH application data while keeping the schema.
-- Run this in the correct Supabase project before testing from an empty state.
-- Auth users and Storage files must be removed from their Supabase dashboard sections.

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
