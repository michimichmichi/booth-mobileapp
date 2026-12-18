-- Removes demo_seed.sql records.
-- Preserves other records.

delete from public.merchant_accounts
where user_id in (
  select id from auth.users
  where lower(email) in (
    'kopi.nako.demo@gmail.com',
    'monte.padel.demo@gmail.com',
    'brulab.demo@gmail.com'
  )
);

delete from public.communities
where id like 'demo-%';

delete from public.menu_items
where id like 'demo-%'
   or id in (
     'kopi-nako-latte', 'kopi-nako-toast',
     'monte-padel-smoothie', 'monte-padel-wrap',
     'brulab-filter', 'brulab-croissant'
   );

delete from public.table_sessions
where id like 'demo-%'
   or id in ('kopi-nako-table-01', 'monte-padel-table-01', 'brulab-table-01');

delete from public.venues
where id in (
  'booth-demo-cafe', 'booth-demo-padel', 'booth-demo-social',
  'kopi-nako-serpong', 'monte-padel', 'brulab'
);
