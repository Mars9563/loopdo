-- 0015: friends, shares and payments keep to their owner; an old spend stays exactly what it was.
begin;
select t.as_user('00000000-0000-0000-0000-00000000000b');
set local role loopdo_user;
insert into public.friends (id, user_id, name) values ('40000000-0000-0000-0000-00000000000b', '00000000-0000-0000-0000-00000000000b', 'B''s friend');
select t.as_user('00000000-0000-0000-0000-00000000000a');
insert into public.friends (id, user_id, name) values ('40000000-0000-0000-0000-00000000000a', '00000000-0000-0000-0000-00000000000a', 'A''s friend');
insert into public.money_categories (id, user_id, name) values ('41000000-0000-0000-0000-00000000000a', '00000000-0000-0000-0000-00000000000a', 'Food');
insert into public.spends (id, user_id, loopdo_date, logged_at, category_id, amount) values ('42000000-0000-0000-0000-00000000000a', '00000000-0000-0000-0000-00000000000a', '2026-12-25', now(), '41000000-0000-0000-0000-00000000000a', 100);
do $$
declare tbl text;
begin
  if (select count(*) from public.friends) <> 1 then raise exception 'FAIL friends: A sees B''s friend'; end if;
  if exists (select 1 from public.spends where bill is not null or paid_by is not null) then raise exception 'FAIL friends: a plain spend has a bill'; end if;
  foreach tbl in array array['friends', 'spend_shares', 'friend_payments'] loop
    perform t.expect_error(format('delete from public.%I', tbl), '42501', 'the app deletes from ' || tbl);
    if not has_table_privilege('loopdo_backup', 'public.' || tbl, 'select') or not has_table_privilege('powersync_role', 'public.' || tbl, 'select') then
      raise exception 'FAIL friends: % is not backed up or not synced', tbl;
    end if;
    if not exists (select 1 from pg_publication_tables where pubname = 'powersync' and tablename = tbl) then raise exception 'FAIL friends: % is not published', tbl; end if;
  end loop;
end $$;
select t.expect_error($q$update public.spends set bill = 300, paid_by = '40000000-0000-0000-0000-00000000000b'$q$, '23503', 'B''s friend pays for A');
select t.expect_error($q$insert into public.spend_shares (id, user_id, spend_id, friend_id, amount) values (gen_random_uuid(), '00000000-0000-0000-0000-00000000000a', '42000000-0000-0000-0000-00000000000a', '40000000-0000-0000-0000-00000000000b', 100)$q$, '23503', 'A shares with B''s friend');
select t.expect_error($q$insert into public.friend_payments (id, user_id, friend_id, loopdo_date, logged_at, amount) values (gen_random_uuid(), '00000000-0000-0000-0000-00000000000a', '40000000-0000-0000-0000-00000000000a', '2026-12-25', now(), 0)$q$, '23514', 'nothing handed over');
update public.spends set bill = 300, paid_by = '40000000-0000-0000-0000-00000000000a';
insert into public.spend_shares (id, user_id, spend_id, friend_id, amount) values (gen_random_uuid(), '00000000-0000-0000-0000-00000000000a', '42000000-0000-0000-0000-00000000000a', '40000000-0000-0000-0000-00000000000a', 200);
insert into public.friend_payments (id, user_id, friend_id, loopdo_date, logged_at, amount) values (gen_random_uuid(), '00000000-0000-0000-0000-00000000000a', '40000000-0000-0000-0000-00000000000a', '2026-12-25', now(), -100);
rollback;
