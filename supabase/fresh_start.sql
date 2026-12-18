-- Destructive: clears BOOTH data but keeps the schema.
-- Run only in the test project.
-- Remove Auth users and Storage files separately.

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
