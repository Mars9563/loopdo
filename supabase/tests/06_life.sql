-- 0014: the life tables keep to their owner, refuse nonsense, and the admin's functions answer only an admin.
begin;
update public.profiles set is_admin = true where id = '00000000-0000-0000-0000-00000000000a';
select t.as_user('00000000-0000-0000-0000-00000000000b');
set local role loopdo_user;
insert into public.books (id, user_id, title, pages, cloth) values ('30000000-0000-0000-0000-00000000000b', '00000000-0000-0000-0000-00000000000b', 'B''s book', 100, 'navy');
insert into public.goals (id, user_id, title, kind) values ('31000000-0000-0000-0000-00000000000b', '00000000-0000-0000-0000-00000000000b', 'B''s goal', 'goal');
select t.as_user('00000000-0000-0000-0000-00000000000a');
do $$
declare tbl text; n int;
begin
  if (select count(*) from public.books) + (select count(*) from public.goals) <> 0 then raise exception 'FAIL life: A sees B''s rows'; end if;
  foreach tbl in array array['tracker_targets', 'water_logs', 'sleep_logs', 'food_logs', 'books', 'book_reads', 'reading_logs',
                             'money_categories', 'spends', 'goals', 'goal_links', 'weigh_ins'] loop
    perform t.expect_error(format('delete from public.%I', tbl), '42501', 'the app deletes from ' || tbl);
    if not has_table_privilege('loopdo_backup', 'public.' || tbl, 'select') or not has_table_privilege('powersync_role', 'public.' || tbl, 'select') then
      raise exception 'FAIL life: % is not backed up or not synced', tbl;
    end if;
  end loop;
end $$;
select t.expect_error($q$insert into public.water_logs (id, user_id, loopdo_date, logged_at, ml) values (gen_random_uuid(), '00000000-0000-0000-0000-00000000000b', '2026-12-25', now(), 250)$q$, '42501', 'A drinks for B');
select t.expect_error($q$insert into public.book_reads (id, user_id, book_id, started_on) values (gen_random_uuid(), '00000000-0000-0000-0000-00000000000a', '30000000-0000-0000-0000-00000000000b', '2026-12-25')$q$, '23503', 'A reads B''s book');
select t.expect_error($q$insert into public.goals (id, user_id, title, kind, after_goal_id) values (gen_random_uuid(), '00000000-0000-0000-0000-00000000000a', 'x', 'goal', '31000000-0000-0000-0000-00000000000b')$q$, '23503', 'A chains to B''s goal');
select t.expect_error($q$insert into public.sleep_logs (id, user_id, loopdo_date, slept_min, woke_min) values (gen_random_uuid(), '00000000-0000-0000-0000-00000000000a', '2026-12-25', 400, 410)$q$, '23514', 'a night of 10 minutes');
insert into public.sleep_logs (id, user_id, loopdo_date, slept_min, woke_min) values (gen_random_uuid(), '00000000-0000-0000-0000-00000000000a', '2026-12-25', 1410, 390);
select t.expect_error($q$insert into public.goals (id, user_id, title, kind, end_date, passed_on) values (gen_random_uuid(), '00000000-0000-0000-0000-00000000000a', 'N4', 'goal', '2027-07-04', '2027-07-03')$q$, '23514', 'a goal passed before its date');
insert into public.goals (id, user_id, title, kind, end_date, passed_on) values (gen_random_uuid(), '00000000-0000-0000-0000-00000000000a', 'N4', 'goal', '2027-07-04', '2027-07-04');
select public.note_seen();
-- A is an admin; B is not.
select t.as_user('00000000-0000-0000-0000-00000000000b');
select t.expect_error('select * from public.admin_accounts()', 'P0001', 'B lists the accounts');
select t.expect_error($q$select public.admin_invite('friend@test.local')$q$, 'P0001', 'B invites');
select t.expect_error('select * from public.admin_invites()', 'P0001', 'B lists invites');
select t.expect_error('select public.admin_last_backup()', 'P0001', 'B asks for the backup');
select t.expect_error('select * from public.invites', '42501', 'B reads invites directly');
select t.as_user('00000000-0000-0000-0000-00000000000a');
do $$ begin
  if (select count(*) from public.admin_accounts()) < 2 then raise exception 'FAIL life: the admin sees no accounts'; end if;
  if (select last_seen_at from public.admin_accounts() where email = 'a@test.local') is null then raise exception 'FAIL life: last sync not noted'; end if;
end $$;
select public.admin_invite('  Friend@Test.local ');
reset role;
update public.app_config set signups_enabled = false;
set local role supabase_auth_admin;
do $$ begin
  if public.hook_before_user_created('{"user": {"email": "FRIEND@test.local"}}'::jsonb) <> '{}'::jsonb then raise exception 'FAIL life: an invited email was refused'; end if;
  if public.hook_before_user_created('{"user": {"email": "stranger@test.local"}}'::jsonb) = '{}'::jsonb then raise exception 'FAIL life: a stranger got in'; end if;
  if public.hook_before_user_created('{"user": {}}'::jsonb) = '{}'::jsonb then raise exception 'FAIL life: a sign-up without an email got in'; end if;
end $$;
rollback;

begin;
set local role loopdo_backup;
select public.note_backup();
select t.expect_error('delete from public.backup_runs', '42501', 'the backup role deletes');
rollback;
