-- LoopDo 0015 (money with friends): bills shared with friends, and money handed over between them.
-- Only adds: two columns that stay empty on every spend there is, and three tables.
-- spends.amount stays what it always was: my own share, and the only thing that counts against the month's limit.
-- What a friend owes is never stored: the app adds it up from the bills and the payments (shared/.../life/Money.kt).

create table if not exists public.friends (
  id         uuid primary key,
  user_id    uuid not null references auth.users (id) on delete cascade,
  name       text not null check (btrim(name) <> '' and char_length(name) <= 60),
  sort_order integer not null default 0,
  deleted_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (id, user_id)
);

-- bill = the whole bill, null for a spend that was only mine; paid_by = the friend who paid it, null = I did.
-- bill >= amount is not checked here: two devices may each send half of a change, and a refusal would lose it.
alter table public.spends add column if not exists bill bigint check (bill between 1 and 1000000000000);
alter table public.spends add column if not exists paid_by uuid;
do $$ begin
  if not exists (select 1 from pg_constraint where conname = 'spends_paid_by' and conrelid = 'public.spends'::regclass) then
    alter table public.spends add constraint spends_paid_by foreign key (paid_by, user_id) references public.friends (id, user_id);
  end if;
end $$;
create index if not exists spends_paid_by_friend on public.spends (paid_by, user_id) where paid_by is not null;

create table if not exists public.spend_shares (
  id         uuid primary key,
  user_id    uuid not null references auth.users (id) on delete cascade,
  spend_id   uuid not null,
  friend_id  uuid not null,
  amount     bigint not null check (amount between 1 and 1000000000000),
  deleted_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (id, user_id),
  unique (spend_id, friend_id),
  foreign key (spend_id, user_id) references public.spends (id, user_id) on delete cascade,
  foreign key (friend_id, user_id) references public.friends (id, user_id) on delete cascade -- only an account wipe ever deletes
);
create index if not exists spend_shares_friend on public.spend_shares (friend_id, user_id);

-- Money handed over, paying back or lending: more than 0 = I gave it to them, less than 0 = they gave it to me.
create table if not exists public.friend_payments (
  id          uuid primary key,
  user_id     uuid not null references auth.users (id) on delete cascade,
  friend_id   uuid not null,
  loopdo_date date not null,
  logged_at   timestamptz not null,
  amount      bigint not null check (amount <> 0 and amount between -1000000000000 and 1000000000000),
  what        text check (char_length(what) <= 200),
  deleted_at  timestamptz,
  created_at  timestamptz not null default now(),
  updated_at  timestamptz not null default now(),
  unique (id, user_id),
  foreign key (friend_id, user_id) references public.friends (id, user_id) on delete cascade
);
create index if not exists friend_payments_friend on public.friend_payments (friend_id, user_id);

-- As in 0014: own rows only, the app may add and change but never delete, sync and backup may read.
do $$
declare tbl text;
begin
  foreach tbl in array array['friends', 'spend_shares', 'friend_payments'] loop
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
