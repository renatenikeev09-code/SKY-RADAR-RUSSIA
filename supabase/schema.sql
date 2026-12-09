-- Region-level official civilian alerts only.
-- No coordinates, object tracks, altitudes, speeds, or predicted routes.
create table if not exists public.alerts (
    id uuid primary key default gen_random_uuid(),
    region_name text not null,
    title text not null,
    details text not null default '',
    level text not null check (level in ('warning', 'active', 'cleared', 'info')),
    source_name text not null,
    source_url text,
    published_at timestamptz not null,
    expires_at timestamptz not null,
    is_official boolean not null default false,
    created_at timestamptz not null default now()
);
create index if not exists alerts_published_at_idx on public.alerts (published_at desc);
create index if not exists alerts_region_expires_idx on public.alerts (region_name, expires_at);
alter table public.alerts enable row level security;
drop policy if exists "Public can read official regional alerts" on public.alerts;
create policy "Public can read official regional alerts"
    on public.alerts for select to anon, authenticated
    using (is_official = true);
revoke insert, update, delete on public.alerts from anon, authenticated;
grant select on public.alerts to anon, authenticated;
