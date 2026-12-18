-- Replace the venue ID before running.
-- Add image URLs later.
do $$
declare
  target_venue text := 'kingkong-mahjong-d813ad17';
begin
  if not exists (
    select 1
    from public.venues
    where id = target_venue
      and (
        category ilike '%mahjong%'
        or category ilike '%game%'
        or category ilike '%board%'
      )
  ) then
    raise exception 'Venue ID is missing or is not a game/mahjong venue: %', target_venue;
  end if;

  insert into public.menu_items (id, venue_id, name, category, description, price, image_url, is_active)
  values
    (target_venue || '-menu-french-fries', target_venue, 'French Fries', 'Snacks', 'Crispy fries with a savoury seasoning.', 18000, null, true),
    (target_venue || '-menu-truffle-fries', target_venue, 'Truffle Fries', 'Snacks', 'Crispy fries with truffle seasoning and parmesan.', 28000, null, true),
    (target_venue || '-menu-chicken-wings', target_venue, 'Chicken Wings', 'Snacks', 'Juicy chicken wings with your choice of sauce.', 32000, null, true),
    (target_venue || '-menu-karaage', target_venue, 'Chicken Karaage', 'Snacks', 'Japanese-style crispy fried chicken bites.', 30000, null, true),
    (target_venue || '-menu-nachos', target_venue, 'Loaded Nachos', 'Snacks', 'Tortilla chips with cheese, salsa, and jalapeño.', 30000, null, true),
    (target_venue || '-menu-gyoza', target_venue, 'Chicken Gyoza', 'Snacks', 'Pan-fried dumplings served with dipping sauce.', 28000, null, true),
    (target_venue || '-menu-edamame', target_venue, 'Edamame', 'Snacks', 'Steamed edamame with a light salt topping.', 20000, null, true),
    (target_venue || '-menu-mini-pizza', target_venue, 'Mini Pizza', 'Meals', 'Personal-size pizza with mozzarella and beef pepperoni.', 38000, null, true),
    (target_venue || '-menu-chicken-sandwich', target_venue, 'Chicken Sandwich', 'Meals', 'Toasted sandwich with chicken, lettuce, and house sauce.', 35000, null, true),
    (target_venue || '-menu-iced-tea', target_venue, 'Iced Tea', 'Drinks', 'Refreshing sweet iced tea.', 12000, null, true),
    (target_venue || '-menu-mineral-water', target_venue, 'Mineral Water', 'Drinks', 'Chilled bottled mineral water.', 8000, null, true),
    (target_venue || '-menu-iced-coffee', target_venue, 'Iced Coffee', 'Drinks', 'Cold coffee with milk and a smooth finish.', 22000, null, true)
  on conflict (id) do update set
    name = excluded.name,
    category = excluded.category,
    description = excluded.description,
    price = excluded.price,
    is_active = true;
end $$;

select id, name, category, price, image_url
from public.menu_items
where venue_id = 'kingkong-mahjong-d813ad17'
order by category, name;
