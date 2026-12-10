package app.garage_manager.core.deadline

/**
 * Decides which deadlines to notify about. A deadline is notified once when it becomes due soon and once more when it
 * becomes overdue; a changed limit (a new due date or mileage) counts as a new deadline. The caller stores the keys it
 * has notified and passes them back.
 */
object NotificationPlanner {

    data class Plan(
        /** The deadlines to notify now, most urgent first, each with the key to remember. */
        val toNotify: List<Pair<Deadline, String>>,
        /** The keys to keep: those still pressing. Keys of deadlines that were dealt with are dropped. */
        val keep: Set<String>,
    )

    fun plan(deadlines: List<Deadline>, alreadySent: Set<String>): Plan {
        val pressing = deadlines.filter { it.isPressing }.sortedWith(Deadlines.urgency)
        val keyed = pressing.map { it to keyOf(it) }
        return Plan(
            toNotify = keyed.filter { (_, key) -> key !in alreadySent },
            keep = keyed.map { it.second }.toSet(),
        )
    }

    fun keyOf(deadline: Deadline): String =
        listOf(deadline.key, deadline.dueDate?.toString().orEmpty(), deadline.dueM?.toString().orEmpty(), deadline.status.name)
            .joinToString("|")
}
