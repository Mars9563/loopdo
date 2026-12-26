package app.loopdo.server.upload

/** How a JSON value is bound: as text, cast by Postgres. */
enum class Col(val cast: String) {
    TEXT(""), INT("::int"), LONG("::bigint"), BOOL("::boolean"), DATE("::date"), TIME("::time"),
    TIMESTAMPTZ("::timestamptz"), UUID("::uuid"), JSONB("::jsonb"), SMALLINT_ARRAY("::smallint[]"),
}

/**
 * What the phone may write. `id` and `user_id` are never in [columns]: the id comes
 * from the op and user_id from the token. Columns decided by the server
 * (`verified`, `completed_on`) are not listed, so a client can't send them.
 */
data class TableSpec(val name: String, val ops: Set<String>, val columns: Map<String, Col>)

private val ALL = setOf("PUT", "PATCH", "DELETE")
/** One row per day or slot, only ever overwritten. (Above [TABLES]: top-level values are set up in order.) */
private val KEEPS_NO_DELETED_AT = setOf("tracker_targets", "weigh_ins")

val TABLES: Map<String, TableSpec> = listOf(
    TableSpec("profiles", setOf("PATCH"), mapOf(
        "display_name" to Col.TEXT, "onboarded_at" to Col.TIMESTAMPTZ, "settings" to Col.JSONB)),
    TableSpec("habits", ALL, mapOf(
        "title" to Col.TEXT, "kind" to Col.TEXT, "target" to Col.INT, "reminder_time" to Col.TIME,
        "archived_on" to Col.DATE, "sort_order" to Col.INT,
        "step" to Col.INT, "unit" to Col.TEXT, "color" to Col.TEXT, "deleted_at" to Col.TIMESTAMPTZ,
        "evidence" to Col.JSONB)), // proof of when an archive was made; checked, not stored (M6.5)
    TableSpec("habit_schedules", setOf("PUT", "DELETE"), mapOf(
        "habit_id" to Col.UUID, "valid_from" to Col.DATE, "recurrence" to Col.TEXT, "weekdays" to Col.SMALLINT_ARRAY,
        "target" to Col.INT, "evidence" to Col.JSONB)),
    TableSpec("habit_logs", setOf("PUT", "PATCH"), mapOf(
        "habit_id" to Col.UUID, "loopdo_date" to Col.DATE, "count" to Col.INT,
        "completed_at" to Col.TIMESTAMPTZ, "evidence" to Col.JSONB)),
    TableSpec("lists", ALL, mapOf("name" to Col.TEXT, "sort_order" to Col.INT)),
    TableSpec("tasks", ALL, mapOf(
        "list_id" to Col.UUID, "title" to Col.TEXT, "notes" to Col.TEXT, "due_date" to Col.DATE,
        "due_time" to Col.TIME, "repeat_rule" to Col.JSONB, "template_id" to Col.UUID,
        "occurrence_date" to Col.DATE, "completed_at" to Col.TIMESTAMPTZ, "evidence" to Col.JSONB,
        "sort_order" to Col.INT, "generated_through" to Col.DATE,
        "skip_if_missed" to Col.BOOL, "skipped_on" to Col.DATE)), // M12: the series' switch; a copy's stored skip (see Apply.taskRules)
    TableSpec("subtasks", ALL, mapOf(
        "task_id" to Col.UUID, "title" to Col.TEXT, "done" to Col.BOOL, "sort_order" to Col.INT)),
    TableSpec("journal_entries", ALL, mapOf("loopdo_date" to Col.DATE, "text" to Col.TEXT, "mood" to Col.INT)),
    TableSpec("journal_photos", setOf("PUT", "DELETE"), mapOf(
        "entry_id" to Col.UUID, "r2_key" to Col.TEXT, "width" to Col.INT, "height" to Col.INT,
        "bytes" to Col.INT, "sort_order" to Col.INT, "added_at" to Col.TIMESTAMPTZ)),
    // M8: the weekly focus (removed = deleted_at set inside its window; evidence proves when, checked not stored).
    TableSpec("weekly_focus", setOf("PUT", "PATCH"), mapOf(
        "week_start" to Col.DATE, "kind" to Col.TEXT, "item_id" to Col.UUID, "title" to Col.TEXT, "goal" to Col.INT,
        "deadline" to Col.DATE, "sort_order" to Col.INT, "deleted_at" to Col.TIMESTAMPTZ, "evidence" to Col.JSONB)),
    // M10 D7: a laptop's "in use" signal (id = uuidV5(user, "presence:<device_id>"), active_until clamped by the server).
    TableSpec("device_presence", setOf("PUT", "PATCH"), mapOf("device_id" to Col.UUID, "active_until" to Col.TIMESTAMPTZ)),
    // M6.5: a journal line is its own row (deleted = deleted_at set, never removed).
    TableSpec("journal_lines", setOf("PUT", "PATCH"), mapOf(
        "entry_id" to Col.UUID, "stamped_at" to Col.TIMESTAMPTZ, "text" to Col.TEXT, "edited_at" to Col.TIMESTAMPTZ,
        "deleted_at" to Col.TIMESTAMPTZ, "sort_order" to Col.INT)),
    // Life features (0014). Never deleted: deleted_at is set. The dated ones may be for any day up to today.
    life("tracker_targets", "tracker" to Col.TEXT, "valid_from" to Col.DATE, "value" to Col.LONG),
    life("water_logs", "loopdo_date" to Col.DATE, "logged_at" to Col.TIMESTAMPTZ, "ml" to Col.INT),
    life("sleep_logs", "loopdo_date" to Col.DATE, "slept_min" to Col.INT, "woke_min" to Col.INT),
    life("food_logs", "loopdo_date" to Col.DATE, "part" to Col.INT, "logged_at" to Col.TIMESTAMPTZ, "kcal" to Col.INT, "what" to Col.TEXT),
    life("books", "title" to Col.TEXT, "author" to Col.TEXT, "pages" to Col.INT, "cloth" to Col.TEXT, "sort_order" to Col.INT),
    life("book_reads", "book_id" to Col.UUID, "started_on" to Col.DATE, "finished_on" to Col.DATE, "front_at" to Col.TIMESTAMPTZ),
    life("reading_logs", "read_id" to Col.UUID, "loopdo_date" to Col.DATE, "logged_at" to Col.TIMESTAMPTZ, "pages" to Col.INT),
    life("money_categories", "name" to Col.TEXT, "sort_order" to Col.INT),
    life("spends", "loopdo_date" to Col.DATE, "logged_at" to Col.TIMESTAMPTZ, "category_id" to Col.UUID, "what" to Col.TEXT, "amount" to Col.LONG,
        "bill" to Col.LONG, "paid_by" to Col.UUID), // 0015: a shared bill; amount stays my own share
    life("friends", "name" to Col.TEXT, "sort_order" to Col.INT),
    life("spend_shares", "spend_id" to Col.UUID, "friend_id" to Col.UUID, "amount" to Col.LONG),
    life("friend_payments", "friend_id" to Col.UUID, "loopdo_date" to Col.DATE, "logged_at" to Col.TIMESTAMPTZ, "amount" to Col.LONG, "what" to Col.TEXT),
    life("goals", "title" to Col.TEXT, "kind" to Col.TEXT, "year" to Col.INT, "end_date" to Col.DATE, "after_goal_id" to Col.UUID,
        "target" to Col.LONG, "direction" to Col.TEXT, "jlpt" to Col.INT, "sort_order" to Col.INT, "passed_on" to Col.DATE,
        "layout_phone" to Col.JSONB, "layout_laptop" to Col.JSONB),
    life("goal_links", "goal_id" to Col.UUID, "kind" to Col.TEXT, "item_id" to Col.UUID, "tracker" to Col.TEXT),
    life("weigh_ins", "goal_id" to Col.UUID, "slot" to Col.TEXT, "weighed_on" to Col.DATE, "grams" to Col.INT),
).associateBy { it.name }

private fun life(name: String, vararg columns: Pair<String, Col>) =
    TableSpec(name, setOf("PUT", "PATCH"), if (name in KEEPS_NO_DELETED_AT) mapOf(*columns) else mapOf(*columns, "deleted_at" to Col.TIMESTAMPTZ))

/** Server-decided columns, written alongside the client's. */
val SERVER_COLUMNS: Map<String, Col> = mapOf("verified" to Col.BOOL, "completed_on" to Col.DATE, "late_since" to Col.DATE)
