-- 0013: a series can be set to "skip if missed" (tasks.skip_if_missed) and a copy can carry the permanent record that
-- its day was skipped (tasks.skipped_on). Both are nullable with no default, so existing rows are untouched.
begin;
set local role postgres;
do $$
declare
  r record;
begin
  for r in select column_name, data_type, is_nullable, column_default
           from information_schema.columns
           where table_schema = 'public' and table_name = 'tasks' and column_name in ('skip_if_missed', 'skipped_on') loop
    if r.is_nullable <> 'YES' or r.column_default is not null then
      raise exception 'FAIL skip: % must be nullable with no default', r.column_name;
    end if;
  end loop;
  if (select count(*) from information_schema.columns
      where table_schema = 'public' and table_name = 'tasks' and column_name in ('skip_if_missed', 'skipped_on')) <> 2 then
    raise exception 'FAIL skip: tasks needs skip_if_missed and skipped_on';
  end if;
end $$;

-- An existing task keeps null in both; the columns take a value.
insert into public.tasks (id, user_id, title, due_date)
values ('40000000-0000-0000-0000-0000000000b1', '00000000-0000-0000-0000-00000000000a', 'lipoma drops', '2026-12-10');
do $$
begin
  if (select skip_if_missed is not null or skipped_on is not null from public.tasks where id = '40000000-0000-0000-0000-0000000000b1') then
    raise exception 'FAIL skip: a new task must have null in both';
  end if;
  update public.tasks set skip_if_missed = true, skipped_on = '2026-12-10' where id = '40000000-0000-0000-0000-0000000000b1';
  if (select skip_if_missed <> true or skipped_on <> date '2026-12-10' from public.tasks where id = '40000000-0000-0000-0000-0000000000b1') then
    raise exception 'FAIL skip: the columns did not take their values';
  end if;
end $$;
rollback;
