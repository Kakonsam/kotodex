-- MatkizScanner: таблицы и хранилище для общей галереи.
-- Выполнить один раз в Supabase: SQL Editor -> New query -> вставить -> Run.

create table if not exists players (
  id uuid primary key,
  name text not null,
  created_at timestamptz default now()
);

create table if not exists posts (
  id uuid primary key default gen_random_uuid(),
  player_id uuid not null,
  player_name text not null,
  cat_name text not null,
  image_url text not null,
  created_at timestamptz default now()
);

create table if not exists donations (
  id bigint generated always as identity primary key,
  from_id uuid not null,
  from_name text not null,
  to_id uuid not null,
  amount int not null check (amount > 0),
  created_at timestamptz default now()
);

alter table players enable row level security;
alter table posts enable row level security;
alter table donations enable row level security;

drop policy if exists "app players" on players;
drop policy if exists "app posts" on posts;
drop policy if exists "app donations" on donations;
create policy "app players" on players for all to anon using (true) with check (true);
create policy "app posts" on posts for all to anon using (true) with check (true);
create policy "app donations" on donations for all to anon using (true) with check (true);

insert into storage.buckets (id, name, public)
values ('cats', 'cats', true)
on conflict (id) do nothing;

drop policy if exists "cats upload" on storage.objects;
drop policy if exists "cats read" on storage.objects;
create policy "cats upload" on storage.objects for insert to anon with check (bucket_id = 'cats');
create policy "cats read" on storage.objects for select to anon using (bucket_id = 'cats');
