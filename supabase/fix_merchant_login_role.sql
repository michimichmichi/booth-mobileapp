-- Run once in Supabase.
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
