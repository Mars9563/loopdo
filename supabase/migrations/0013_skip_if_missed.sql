-- LoopDo 0013 (M12 #1, "skip if missed"): a repeating task can be set to skip a day that ends untouched instead of
-- letting it pile up as late (the owner's medicine: they cannot take two days of drops in one day).
--   tasks.skip_if_missed  on the SERIES' own row: true = a copy whose day ends untouched is skipped. null = off.
--   tasks.skipped_on      on a COPY: the permanent record that its day was skipped (= its due_date). It outlives the
--                         switch and the series, so turning the switch off or deleting the series never turns old
--                         skipped days into a late pile. A ticked copy is done whatever this says (completion wins).
-- Only adds two nullable columns with no default: nothing existing is touched, rewritten or removed. The API rule
-- (Tables.kt / Apply.kt taskRules) accepts a skipped_on only on an open series copy, equal to its due_date.
-- PowerSync: the `tasks` stream is SELECT *, so the columns sync without a config change (a nullable column is safe).
-- Design: docs/superpowers/specs/2026-12-12-skip-if-missed-design.md (private).

alter table public.tasks
  add column if not exists skip_if_missed boolean,
  add column if not exists skipped_on date;
