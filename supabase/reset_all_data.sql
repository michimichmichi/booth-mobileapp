-- Destructive: removes BOOTH application data.
-- Run only in the intended project.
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
