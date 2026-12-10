package app.garage_manager.core.papers

import app.garage_manager.core.model.InsurancePolicy
import app.garage_manager.core.model.Reminder

/** Which papers are current, shared by the Papers tab and the deadlines. */
object Papers {
    /** The policy that runs the longest: an older one that expired is covered by its renewal. */
    fun currentPolicy(policies: List<InsurancePolicy>): InsurancePolicy? = policies.maxByOrNull { it.expiryDate }

    /** Open reminders, and at most [doneLimit] completed ones, each in the order given. */
    fun openAndDone(reminders: List<Reminder>, doneLimit: Int): Pair<List<Reminder>, List<Reminder>> =
        reminders.filter { !it.isCompleted } to reminders.filter { it.isCompleted }.take(doneLimit)
}
