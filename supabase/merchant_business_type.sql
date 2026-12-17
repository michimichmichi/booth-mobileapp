-- Merchant onboarding: persist the business type chosen during account creation.
-- This changes schema only; it does not delete or rewrite existing test data.
alter table public.merchant_accounts
    add column if not exists business_type text not null default 'RESTAURANT';

alter table public.merchant_accounts
    drop constraint if exists merchant_accounts_business_type_check;

alter table public.merchant_accounts
    add constraint merchant_accounts_business_type_check
    check (business_type in ('RESTAURANT', 'SPORTS'));

create or replace function public.create_merchant_venue(
    venue_name text,
    venue_business_type text default 'RESTAURANT'
)
returns text
language plpgsql
security definer
set search_path = public
as $$
declare
    new_id text;
begin
    if auth.uid() is null then
        raise exception 'authentication required';
    end if;

    new_id := regexp_replace(lower(trim(venue_name)), '[^a-z0-9]+', '-', 'g')
        || '-' || left(replace(auth.uid()::text, '-', ''), 8);

    insert into public.venues (id, name, category, address, operating_hours, price_range, amenities, is_verified_partner)
    values (new_id, trim(venue_name), '', '', '', '', '[]'::jsonb, false)
    on conflict (id) do nothing;

    insert into public.merchant_accounts (user_id, venue_id, business_type, role)
    values (
        auth.uid(),
        new_id,
        case when venue_business_type = 'SPORTS' then 'SPORTS' else 'RESTAURANT' end,
        'manager'
    )
    on conflict (user_id) do update
        set venue_id = excluded.venue_id,
            business_type = excluded.business_type;

    return new_id;
end;
$$;

grant execute on function public.create_merchant_venue(text, text) to authenticated;
