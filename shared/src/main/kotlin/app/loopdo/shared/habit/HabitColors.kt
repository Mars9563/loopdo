package app.loopdo.shared.habit

/** The nine colours a habit can have (locked, 2026-12-25), in the order new habits get them. Green stays for tasks. */
val HABIT_COLORS: List<String> = listOf("cyan", "magenta", "yellow", "teal", "lime", "pink", "blue", "orange", "violet")

/** The colour for one more habit: the first one not used yet, or the one used least. */
fun nextHabitColor(used: List<String>): String = HABIT_COLORS.minBy { c -> used.count { it == c } }

/** Every habit's colour, [habits] = (id, colour or null) in list order. The ones without one get what is free. */
fun habitColors(habits: List<Pair<String, String?>>): Map<String, String> {
    val used = habits.mapNotNull { it.second }.toMutableList()
    return habits.associate { (id, c) -> id to (c ?: nextHabitColor(used).also { used += it }) }
}
