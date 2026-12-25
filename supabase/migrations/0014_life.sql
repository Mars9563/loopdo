-- LoopDo 0014 (life features): water, sleep, food, books, money, goals; a colour per habit; admin invites and health.
-- Only adds columns, tables and functions; nothing existing is changed or removed, except that the sign-up hook also
-- lets an invited email in while sign-ups are closed.
-- The app never deletes a row here: a delete sets deleted_at. Amounts are hundredths, so a currency is only a sign.
-- Design: docs/superpowers/specs/2026-12-25-life-features-design.md (private).

alter table public.habits add column if not exists color text
  check (color in ('blue', 'cyan', 'teal', 'lime', 'yellow', 'orange', 'pink', 'magenta', 'violet'));

-- A target from a day on: a new one never re-judges the days before it.
create table if not exists public.tracker_targets (
  id         uuid primary key,
  user_id    uuid not null references auth.users (id) on delete cascade,
  tracker    text not null check (tracker in ('water', 'sleep', 'food', 'reading', 'money')),
  valid_from date not null,
  value      bigint not null check (value between 1 and 1000000000000),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (id, user_id),
  unique (user_id, tracker, valid_from)
);

create table if not exists public.water_logs (
  id          uuid primary key,
  user_id     uuid not null references auth.users (id) on delete cascade,
  loopdo_date date not null,
  logged_at   timestamptz not null,
  ml          integer not null check (ml between 1 and 10000),
  deleted_at  timestamptz,
  created_at  timestamptz not null default now(),
  updated_at  timestamptz not null default now(),
  unique (id, user_id)
);
create index if not exists water_logs_day on public.water_logs (user_id, loopdo_date);

-- One night per morning, as clock times (minutes after midnight), exactly as typed.
create table if not exists public.sleep_logs (
  id          uuid primary key,
  user_id     uuid not null references auth.users (id) on delete cascade,
  loopdo_date date not null,
  slept_min   integer not null check (slept_min between 0 and 1439),
  woke_min    integer not null check (woke_min between 0 and 1439),
  deleted_at  timestamptz,
  created_at  timestamptz not null default now(),
  updated_at  timestamptz not null default now(),
  unique (id, user_id),
  unique (user_id, loopdo_date),
  check (mod(woke_min - slept_min + 1440, 1440) between 30 and 960)
);

create table if not exists public.food_logs (
  id          uuid primary key,
  user_id     uuid not null references auth.users (id) on delete cascade,
  loopdo_date date not null,
  part        integer not null check (part between 0 and 3),
  logged_at   timestamptz not null,
  kcal        integer not null check (kcal between 1 and 20000),
  what        text check (char_length(what) <= 200),
  deleted_at  timestamptz,
  created_at  timestamptz not null default now(),
  updated_at  timestamptz not null default now(),
  unique (id, user_id)
);
create index if not exists food_logs_day on public.food_logs (user_id, loopdo_date);

create table if not exists public.books (
  id         uuid primary key,
  user_id    uuid not null references auth.users (id) on delete cascade,
  title      text not null check (btrim(title) <> '' and char_length(title) <= 200),
  author     text check (char_length(author) <= 200),
  pages      integer not null check (pages between 1 and 20000),
  cloth      text not null check (cloth in ('oxblood', 'rust', 'ochre', 'moss', 'teal', 'sky', 'navy', 'plum', 'rose', 'bone', 'slate')),
  sort_order integer not null default 0,
  deleted_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (id, user_id)
);

-- Each reading of a book is its own row, so reading it again keeps the first one on its year's shelf.
create table if not exists public.book_reads (
  id          uuid primary key,
  user_id     uuid not null references auth.users (id) on delete cascade,
  book_id     uuid not null,
  started_on  date not null,
  finished_on date check (finished_on is null or finished_on >= started_on),
  front_at    timestamptz not null default now(),
  deleted_at  timestamptz,
  created_at  timestamptz not null default now(),
  updated_at  timestamptz not null default now(),
  unique (id, user_id),
  foreign key (book_id, user_id) references public.books (id, user_id) on delete cascade
);
create index if not exists book_reads_book on public.book_reads (book_id, user_id);

create table if not exists public.reading_logs (
  id          uuid primary key,
  user_id     uuid not null references auth.users (id) on delete cascade,
  read_id     uuid not null,
  loopdo_date date not null,
  logged_at   timestamptz not null,
  pages       integer not null check (pages between 1 and 20000),
  deleted_at  timestamptz,
  created_at  timestamptz not null default now(),
  updated_at  timestamptz not null default now(),
  unique (id, user_id),
  foreign key (read_id, user_id) references public.book_reads (id, user_id) on delete cascade
);
create index if not exists reading_logs_day on public.reading_logs (user_id, loopdo_date);
create index if not exists reading_logs_read on public.reading_logs (read_id, user_id);

create table if not exists public.money_categories (
  id         uuid primary key,
  user_id    uuid not null references auth.users (id) on delete cascade,
  name       text not null check (btrim(name) <> '' and char_length(name) <= 60),
  sort_order integer not null default 0,
  deleted_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (id, user_id)
);

create table if not exists public.spends (
  id          uuid primary key,
  user_id     uuid not null references auth.users (id) on delete cascade,
  loopdo_date date not null,
  logged_at   timestamptz not null,
  category_id uuid not null,
  what        text check (char_length(what) <= 200),
  amount      bigint not null check (amount between 1 and 1000000000000),
  deleted_at  timestamptz,
  created_at  timestamptz not null default now(),
  updated_at  timestamptz not null default now(),
  unique (id, user_id),
  foreign key (category_id, user_id) references public.money_categories (id, user_id) on delete cascade -- only an account wipe ever deletes
);
create index if not exists spends_day on public.spends (user_id, loopdo_date);
create index if not exists spends_category on public.spends (category_id, user_id);

create table if not exists public.goals (
  id            uuid primary key,
  user_id       uuid not null references auth.users (id) on delete cascade,
  title         text not null check (btrim(title) <> '' and char_length(title) <= 120),
  kind          text not null check (kind in ('goal', 'place', 'books', 'water', 'sleep', 'weight')),
  year          integer check (year between 2020 and 2200),
  end_date      date,
  after_goal_id uuid,
  target        bigint check (target between 0 and 1000000000000),
  direction     text check (direction in ('down', 'stay', 'up')),
  jlpt          integer check (jlpt between 1 and 5),
  sort_order    integer not null default 0,
  passed_on     date,
  layout_phone  jsonb,
  layout_laptop jsonb,
  deleted_at    timestamptz,
  created_at    timestamptz not null default now(),
  updated_at    timestamptz not null default now(),
  unique (id, user_id),
  foreign key (after_goal_id, user_id) references public.goals (id, user_id),
  check (after_goal_id is distinct from id),
  check (passed_on is null or end_date is null or passed_on >= end_date),
  check ((kind in ('goal', 'place')) = (year is null))
);
create index if not exists goals_after on public.goals (after_goal_id, user_id);

-- What feeds a goal. item_id has no foreign key: a deleted habit or task leaves the link harmless.
create table if not exists public.goal_links (
  id         uuid primary key,
  user_id    uuid not null references auth.users (id) on delete cascade,
  goal_id    uuid not null,
  kind       text not null check (kind in ('habit', 'task', 'tracker')),
  item_id    uuid,
  tracker    text check (tracker in ('water', 'sleep', 'food', 'reading', 'money')),
  deleted_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (id, user_id),
  foreign key (goal_id, user_id) references public.goals (id, user_id) on delete cascade,
  check ((kind = 'tracker' and tracker is not null and item_id is null) or (kind <> 'tracker' and tracker is null and item_id is not null))
);
create index if not exists goal_links_goal on public.goal_links (goal_id, user_id);

create table if not exists public.weigh_ins (
  id         uuid primary key,
  user_id    uuid not null references auth.users (id) on delete cascade,
  goal_id    uuid not null,
  slot       text not null check (slot in ('start', 'end')),
  weighed_on date not null,
  grams      integer not null check (grams between 20000 and 400000),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (id, user_id),
  unique (goal_id, slot),
  foreign key (goal_id, user_id) references public.goals (id, user_id) on delete cascade
);

-- Every synced table: updated_at, own rows only, the app's role may add and change (never delete), sync and backup may read.
do $$
declare tbl text;
begin
  foreach tbl in array array['tracker_targets', 'water_logs', 'sleep_logs', 'food_logs', 'books', 'book_reads', 'reading_logs',
                             'money_categories', 'spends', 'goals', 'goal_links', 'weigh_ins'] loop
    execute format('drop trigger if exists %I on public.%I', tbl || '_updated_at', tbl);
    execute format('create trigger %I before update on public.%I for each row execute function public.set_updated_at()', tbl || '_updated_at', tbl);
    execute format('alter table public.%I enable row level security', tbl);
    execute format('drop policy if exists own_rows on public.%I', tbl);
    execute format('create policy own_rows on public.%I for all to loopdo_user
                      using (user_id = (select public.current_user_id()))
                      with check (user_id = (select public.current_user_id()))', tbl);
    execute format('revoke all on public.%I from anon, authenticated', tbl);
    execute format('grant select, insert, update on public.%I to loopdo_user', tbl);
    execute format('grant select on public.%I to powersync_role, loopdo_backup', tbl);
    if not exists (select 1 from pg_publication_tables where pubname = 'powersync' and schemaname = 'public' and tablename = tbl) then
      execute format('alter publication powersync add table public.%I', tbl);
    end if;
  end loop;
end $$;

-- ---------------------------------------------------------------------------
-- Admin: invites, who has an account, server health. Never synced, never readable directly.
-- ---------------------------------------------------------------------------
create table if not exists public.invites (
  email      text primary key check (email = lower(btrim(email)) and char_length(email) between 3 and 320 and position('@' in email) > 1),
  created_at timestamptz not null default now()
);
create table if not exists public.account_activity (
  user_id      uuid primary key references auth.users (id) on delete cascade,
  last_seen_at timestamptz not null default now()
);
create table if not exists public.backup_runs (
  id          integer primary key default 1 check (id = 1),
  finished_at timestamptz not null
);
do $$
declare tbl text;
begin
  foreach tbl in array array['invites', 'account_activity', 'backup_runs'] loop
    execute format('alter table public.%I enable row level security', tbl);
    execute format('revoke all on public.%I from public, anon, authenticated', tbl);
    execute format('grant select on public.%I to loopdo_backup', tbl);
  end loop;
end $$;

create or replace function public.require_admin() returns void
language plpgsql stable security definer set search_path = '' as $$
begin
  if not coalesce((select is_admin from public.profiles where id = public.current_user_id()), false) then
    raise exception 'NOT_ADMIN' using errcode = 'P0001';
  end if;
end $$;

-- Account names only: email, when it was made, when it last synced. Nothing anybody wrote.
create or replace function public.admin_accounts() returns table (email text, joined_at timestamptz, last_seen_at timestamptz, is_admin boolean)
language plpgsql stable security definer set search_path = '' as $$
begin
  perform public.require_admin();
  return query select u.email::text, p.created_at, a.last_seen_at, p.is_admin
    from public.profiles p join auth.users u on u.id = p.id left join public.account_activity a on a.user_id = p.id
    order by p.created_at;
end $$;

create or replace function public.admin_invites() returns table (email text, created_at timestamptz)
language plpgsql stable security definer set search_path = '' as $$
begin
  perform public.require_admin();
  return query select i.email, i.created_at from public.invites i order by i.created_at;
end $$;

create or replace function public.admin_invite(address text) returns void
language plpgsql security definer set search_path = '' as $$
begin
  perform public.require_admin();
  insert into public.invites (email) values (lower(btrim(address))) on conflict do nothing;
end $$;

create or replace function public.admin_uninvite(address text) returns void
language plpgsql security definer set search_path = '' as $$
begin
  perform public.require_admin();
  delete from public.invites i where i.email = lower(btrim(address));
end $$;

create or replace function public.admin_last_backup() returns timestamptz
language plpgsql stable security definer set search_path = '' as $$
begin
  perform public.require_admin();
  return (select finished_at from public.backup_runs where id = 1);
end $$;

-- The API notes that this account was in touch (at most once a minute).
create or replace function public.note_seen() returns void
language sql security definer set search_path = '' as $$
  insert into public.account_activity (user_id, last_seen_at) values (public.current_user_id(), now())
    on conflict (user_id) do update set last_seen_at = now() where public.account_activity.last_seen_at < now() - interval '1 minute';
$$;

-- The nightly job says a backup finished; its role still can't write anything else.
create or replace function public.note_backup() returns void
language sql security definer set search_path = '' as $$
  insert into public.backup_runs (id, finished_at) values (1, now()) on conflict (id) do update set finished_at = now();
$$;

revoke all on function public.require_admin(), public.admin_accounts(), public.admin_invites(), public.admin_invite(text),
  public.admin_uninvite(text), public.admin_last_backup(), public.note_seen(), public.note_backup() from public, anon, authenticated;
grant execute on function public.admin_accounts(), public.admin_invites(), public.admin_invite(text), public.admin_uninvite(text),
  public.admin_last_backup(), public.note_seen() to loopdo_user;
grant execute on function public.note_backup() to loopdo_backup;

-- Sign-ups closed: an invited email still gets in (Supabase Auth calls this before it creates a user).
create or replace function public.hook_before_user_created(event jsonb) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
begin
  if coalesce((select signups_enabled from public.app_config where id = 1), true)
     or exists (select 1 from public.invites i where i.email = lower(btrim(event -> 'user' ->> 'email'))) then
    return '{}'::jsonb;
  end if;
  return jsonb_build_object('error', jsonb_build_object('http_code', 403, 'message', 'Sign-ups are closed'));
end $$;
