-- Optional demo data for tomorrow's walkthrough.
-- Run schema.sql first, then run this file in Supabase SQL Editor.

insert into public.venues
  (id, name, category, address, distance_km, rating, review_count, price_range,
   operating_hours, amenities, active_booths_count, is_verified_partner, latitude, longitude)
values
  ('booth-demo-cafe', 'Booth Demo Cafe', 'WFC Friendly', 'BSD City, Tangerang', 1.2, 4.8, 128,
   'IDR 35k - 85k', 'Open · 08:00 - 22:00',
   '["High-speed Wi-Fi", "Power outlets", "Air conditioned"]', 4, true, -6.3024, 106.6520),
  ('booth-demo-padel', 'Booth Demo Padel', 'Sports & Padel', 'Alam Sutera, Tangerang', 3.8, 4.9, 96,
   'IDR 50k - 120k', 'Open · 06:00 - 23:00',
   '["Padel courts", "Lounge", "Showers"]', 3, true, -6.2418, 106.6254),
  ('booth-demo-social', 'Booth Demo Social Hub', 'Community', 'Gading Serpong, Tangerang', 2.4, 4.7, 74,
   'IDR 30k - 75k', 'Open · 09:00 - 22:00',
   '["Community tables", "Meeting room", "Wi-Fi"]', 2, true, -6.2410, 106.6280),
  ('kopi-nako-serpong', 'Kopi Nako', 'Coffee & WFC', 'Gading Serpong, Tangerang', 2.1, 4.8, 210,
   'IDR 25k - 75k', 'Open · 07:00 - 22:00',
   '["Wi-Fi", "Power outlets", "Indoor seating"]', 4, true, -6.2415, 106.6275),
  ('monte-padel', 'Monte Padel', 'Sports & Padel', 'BSD City, Tangerang', 3.6, 4.7, 118,
   'IDR 60k - 150k', 'Open · 06:00 - 23:00',
   '["Padel courts", "Locker room", "Cafe"]', 3, true, -6.3020, 106.6510),
  ('brulab', 'Brulab', 'Coffee Lab', 'Alam Sutera, Tangerang', 4.2, 4.9, 86,
   'IDR 30k - 90k', 'Open · 08:00 - 22:00',
   '["Coffee lab", "Study tables", "Wi-Fi"]', 3, true, -6.2425, 106.6245)
on conflict (id) do update set
  name = excluded.name, category = excluded.category, address = excluded.address,
  amenities = excluded.amenities, active_booths_count = excluded.active_booths_count;

insert into public.table_sessions
  (id, venue_id, table_number, location_area, title, circle_type, host_name, host_role,
   host_initials, total_seats, filled_seats, tags, members)
values
  ('demo-cafe-table-01', 'booth-demo-cafe', 'Table 01', 'Window Lounge',
   'Deep Work & Coffee Sprint', 'Focus Circle', 'Booth Host', 'Community Host', 'BH', 4, 2,
   '["Quiet work", "Split bill"]',
   '[{"name":"Booth Host","initials":"BH","is_host":true,"seat_number":1},{"name":"Maya","initials":"M","is_host":false,"seat_number":2}]'),
  ('demo-cafe-table-02', 'booth-demo-cafe', 'Table 02', 'Garden Corner',
   'Founders & Product Chat', 'Networking', 'Raka', 'Host', 'R', 4, 1,
   '["Startup", "Open to all"]',
   '[{"name":"Raka","initials":"R","is_host":true,"seat_number":1}]'),
  ('demo-padel-table-01', 'booth-demo-padel', 'Lounge 01', 'Courtside Lounge',
   'Morning Doubles Meetup', 'Sports Circle', 'Nina', 'Padel Host', 'N', 4, 3,
   '["Intermediate", "All welcome"]',
   '[{"name":"Nina","initials":"N","is_host":true,"seat_number":1},{"name":"Dio","initials":"D","is_host":false,"seat_number":2},{"name":"Ari","initials":"A","is_host":false,"seat_number":3}]'),
  ('demo-social-table-01', 'booth-demo-social', 'Table 05', 'Community Hall',
   'Designers Weekly Circle', 'Creative Circle', 'Sinta', 'Host', 'S', 6, 3,
   '["Design", "Portfolio review"]',
   '[{"name":"Sinta","initials":"S","is_host":true,"seat_number":1},{"name":"Dani","initials":"D","is_host":false,"seat_number":2},{"name":"Leo","initials":"L","is_host":false,"seat_number":3}]'),
  ('kopi-nako-table-01', 'kopi-nako-serpong', 'Table 01', 'Main Hall', 'Coffee & Focus', 'Focus Circle', 'Kopi Host', 'Host', 'KH', 4, 1, '["Quiet work", "Wi-Fi"]', '[{"name":"Kopi Host","initials":"KH","is_host":true,"seat_number":1}]'),
  ('monte-padel-table-01', 'monte-padel', 'Lounge 01', 'Court Lounge', 'Post-match Social', 'Sports Circle', 'Monte Host', 'Host', 'MH', 6, 2, '["Padel", "All welcome"]', '[{"name":"Monte Host","initials":"MH","is_host":true,"seat_number":1},{"name":"Dio","initials":"D","is_host":false,"seat_number":2}]'),
  ('brulab-table-01', 'brulab', 'Table 01', 'Coffee Lab', 'Brewing & Study', 'Community Circle', 'Bru Host', 'Host', 'BH', 4, 1, '["Coffee", "Study"]', '[{"name":"Bru Host","initials":"BH","is_host":true,"seat_number":1}]')
on conflict (id) do update set
  filled_seats = excluded.filled_seats, members = excluded.members, tags = excluded.tags;

update public.venues v
set active_booths_count = (
  select count(*) from public.table_sessions s
  where s.venue_id = v.id
    and coalesce(s.host_name, '') <> ''
    and s.circle_type <> 'Booked'
    and s.closed_at is null
    and s.filled_seats < case when s.is_sport and s.player_limit > 0 then least(s.player_limit, s.total_seats) else s.total_seats end
)
where v.id like 'demo-%' or v.id in ('kopi-nako-serpong', 'monte-padel', 'brulab');

insert into public.menu_items
  (id, venue_id, name, category, description, price, is_active)
values
  ('demo-cafe-americano', 'booth-demo-cafe', 'Iced Americano', 'Beverages', 'Double espresso over ice', 32000, true),
  ('demo-cafe-fries', 'booth-demo-cafe', 'Truffle Fries', 'Snacks', 'Crispy fries with truffle dip', 28000, true),
  ('demo-padel-smoothie', 'booth-demo-padel', 'Protein Smoothie', 'Beverages', 'Banana, berries, and yogurt', 45000, true),
  ('demo-social-tea', 'booth-demo-social', 'Iced Tea', 'Beverages', 'Fresh brewed iced tea', 22000, true)
  ,('kopi-nako-latte', 'kopi-nako-serpong', 'Nako Latte', 'Beverages', 'Smooth espresso with steamed milk', 38000, true)
  ,('kopi-nako-toast', 'kopi-nako-serpong', 'Butter Toast', 'Snacks', 'Toasted bread with butter and kaya', 26000, true)
  ,('monte-padel-smoothie', 'monte-padel', 'Athlete Smoothie', 'Beverages', 'Banana, berries, yogurt, and oats', 45000, true)
  ,('monte-padel-wrap', 'monte-padel', 'Chicken Wrap', 'Food', 'Grilled chicken and fresh vegetables', 52000, true)
  ,('brulab-filter', 'brulab', 'Lab Filter Coffee', 'Beverages', 'Single-origin pour over', 42000, true)
  ,('brulab-croissant', 'brulab', 'Butter Croissant', 'Pastries', 'Fresh baked buttery croissant', 30000, true)
on conflict (id) do update set price = excluded.price, is_active = excluded.is_active;

insert into public.communities
  (id, invite_code, name, venue_id, table_session_id, venue_name, host_name, host_initials, circle_type, member_count, next_session)
values
  ('demo-community-design', 'BTH-DEMO', 'Designers Weekly Circle', 'booth-demo-social', 'demo-social-table-01', 'Booth Demo Social Hub', 'Sinta', 'S', 'Creative Circle', 3, 'Today · 18:00'),
  ('demo-community-focus', 'BTH-FOCUS', 'Deep Work & Coffee Sprint', 'booth-demo-cafe', 'demo-cafe-table-01', 'Booth Demo Cafe', 'Booth Host', 'BH', 'Focus Circle', 2, 'Tomorrow · 09:00')
on conflict (id) do update set
  name = excluded.name, member_count = excluded.member_count, next_session = excluded.next_session;

-- Create these three users once in Authentication > Users, then run this block.
-- Passwords must be created through Supabase Auth and are never stored in this file.
insert into public.merchant_accounts (user_id, venue_id, role)
select u.id, v.venue_id, 'manager'
from (values
  ('kopi.nako.demo@gmail.com', 'kopi-nako-serpong'),
  ('monte.padel.demo@gmail.com', 'monte-padel'),
  ('brulab.demo@gmail.com', 'brulab')
) as v(email, venue_id)
join auth.users u on lower(u.email) = lower(v.email)
on conflict (user_id) do update set venue_id = excluded.venue_id, role = excluded.role;
