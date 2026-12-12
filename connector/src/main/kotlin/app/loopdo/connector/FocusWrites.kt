package app.loopdo.connector

import app.loopdo.client.stats.StatsData
import app.loopdo.client.stats.StatsRows
import app.loopdo.client.stats.buildReview
import kotlinx.coroutines.flow.first

internal fun focusWrites(e: Engine): List<Tool> = listOf(
    write(
        e, "set_focus",
        "Next week's focus (1 or 2 promises), only on Sunday or Monday. add needs item_id from get_review can_pick; set_goal and remove need focus_id.",
        mapOf(
            "action" to obj("type" to "string", "enum" to listOf("add", "set_goal", "remove")),
            "item_id" to string("add: the habit's or task's id"), "focus_id" to string("set_goal, remove: the focus id from get_review"),
            "goal" to int("habits: how many times that week, 1 to 7"),
        ),
        listOf("action"),
        before = { a -> a.uuid("focus_id")?.let { id -> e.row("weekly_focus", id, listOf("week_start", "kind", "item_id", "title", "goal", "deadline"))?.let { obj("focus" to it) } } },
    ) { a ->
        suspend fun existing(): String {
            val id = a.needUuid("focus_id")
            e.row("weekly_focus", id, listOf("id")) ?: throw Refusal("there is no focus with that id. get_review gives them.")
            return id.toString()
        }
        when (a.need("action")) {
            "add" -> {
                val item = a.needUuid("item_id").toString()
                val r = StatsData(e.db).rows().first()
                val review = buildReview(StatsRows(r.versions, r.input.copy(activeDays = emptySet()), emptyMap(), emptySet(), r.focus), e.date(), null)
                val pick = review.picker.firstOrNull { it.itemId == item } ?: throw Refusal("that isn't something that can be picked. get_review lists what can.")
                e.focus.add(review.nextWeek, pick.kind, pick.itemId, pick.title, pick.goal?.let { a.int("goal")?.coerceIn(1, 7) ?: it }, pick.deadline).getOrThrow()
                    .let(java.util.UUID::fromString)
            }
            "set_goal" -> {
                val id = existing()
                e.focus.setGoal(id, a.int("goal") ?: throw Refusal("goal is needed.")).getOrThrow()
                java.util.UUID.fromString(id)
            }
            "remove" -> {
                val id = existing()
                e.focus.remove(id).getOrThrow()
                java.util.UUID.fromString(id)
            }
            else -> throw Refusal("action is add, set_goal or remove.")
        }
    },
)
