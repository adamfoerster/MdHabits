package com.adamfoerster.mdhabits.core.domain.repository

import com.adamfoerster.mdhabits.core.domain.datetime.WeekRange
import com.adamfoerster.mdhabits.core.domain.model.AnnualTheme
import com.adamfoerster.mdhabits.core.domain.model.DailyHealth
import com.adamfoerster.mdhabits.core.domain.model.Penalty
import com.adamfoerster.mdhabits.core.domain.model.PersonalValue
import com.adamfoerster.mdhabits.core.domain.model.PointsEvent
import com.adamfoerster.mdhabits.core.domain.model.Reward
import com.adamfoerster.mdhabits.core.domain.model.Task
import com.adamfoerster.mdhabits.core.domain.model.TaskInstance
import com.adamfoerster.mdhabits.core.domain.model.WeeklyReport
import com.adamfoerster.mdhabits.core.domain.model.WeeklyReview
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

/**
 * Repository interfaces. The storage layer (in-memory fakes for the MVP, Markdown-backed later)
 * implements these; nothing above this line knows about files or Markdown.
 */

interface ThemeRepository {
    fun observeTheme(year: Int): Flow<AnnualTheme?>
    suspend fun getTheme(year: Int): AnnualTheme?
    suspend fun upsertTheme(theme: AnnualTheme)
    suspend fun setObjectiveAchieved(objectiveId: String, achieved: Boolean, on: LocalDate)
}

interface ValueRepository {
    fun observeValues(): Flow<List<PersonalValue>>
    suspend fun getValue(id: String): PersonalValue?
    suspend fun upsert(value: PersonalValue)
    suspend fun delete(id: String)
}

interface PenaltyRepository {
    fun observePenalties(): Flow<List<Penalty>>
    suspend fun getPenalty(id: String): Penalty?
    suspend fun upsert(penalty: Penalty)
    suspend fun delete(id: String)
}

interface TaskRepository {
    fun observeTasks(activeOnly: Boolean = true): Flow<List<Task>>
    suspend fun getTask(id: String): Task?
    suspend fun upsert(task: Task)
    suspend fun delete(id: String)

    // Per-week state.
    fun observeInstances(weekId: String): Flow<List<TaskInstance>>

    /** Whether the week holds planned or completed work yet — put there by planning it (weekly
     *  review, onboarding) or by completing a task in it. Drives the Home weekly-review call to
     *  action. */
    fun observeWeekStarted(weekId: String): Flow<Boolean>

    /** Ids of the tasks completed in any week — what keeps a finished ad-hoc task off every later week. */
    fun observeCompletedTaskIds(): Flow<Set<String>>
    suspend fun setPlanned(weekId: String, taskIds: List<String>)
    suspend fun setCompleted(taskId: String, weekId: String, completed: Boolean, on: LocalDate)
}

interface RewardRepository {
    fun observeRewards(): Flow<List<Reward>>
    suspend fun getReward(id: String): Reward?
    suspend fun upsert(reward: Reward)
    suspend fun delete(id: String)
}

interface PointsLedgerRepository {
    fun observeBalance(): Flow<Int>
    suspend fun currentBalance(): Int
    suspend fun append(event: PointsEvent)
    suspend fun eventsForWeek(weekId: String): List<PointsEvent>

    /** Whether the week is closed: settled and read-only, its history no longer loaded. */
    suspend fun isWeekClosed(weekId: String): Boolean
    suspend fun weeklyReport(weekId: String): WeeklyReport

    /** Every week the journal holds a record for, oldest first — the weeks a report exists for. */
    fun observeRecordedWeekIds(): Flow<List<String>>
}

/** Read-only view into an mdPrayer vault folder, used by the optional daily-prayer sync. */
interface MdPrayerRepository {
    /** Whether [ref] looks like a real mdPrayer vault (a decodable `log/<yyyy-MM>.md` note). */
    suspend fun looksLikeMdPrayerVault(ref: String): Boolean

    /** Dates within [range] mdPrayer recorded as fully prayed (`prayed == total > 0`). */
    suspend fun completedDates(ref: String, range: WeekRange): Set<LocalDate>
}

/** Whether the platform's health store can be used on this device. */
enum class HealthAvailability { AVAILABLE, NOT_INSTALLED, UNSUPPORTED }

/**
 * Read-only access to the platform's health store (Health Connect on Android). Platforms without
 * one bind [UnsupportedHealthDataSource], whose [isSupported] is false and hides every health feature.
 */
interface HealthDataSource {
    val isSupported: Boolean
    suspend fun availability(): HealthAvailability
    suspend fun hasPermissions(): Boolean

    /** Asks the user for read access; true when every permission the app needs was granted. */
    suspend fun requestPermissions(): Boolean

    /** Steps and weight of [date], and the sleep of the night that ended on it. */
    suspend fun readDay(date: LocalDate): DailyHealth
}

/** The [HealthDataSource] of platforms without a health store (iOS and Desktop, for now). */
object UnsupportedHealthDataSource : HealthDataSource {
    override val isSupported = false
    override suspend fun availability() = HealthAvailability.UNSUPPORTED
    override suspend fun hasPermissions() = false
    override suspend fun requestPermissions() = false
    override suspend fun readDay(date: LocalDate) = DailyHealth(date)
}

/** The daily health values recorded into each week's note, so they show up next to the week. */
interface HealthLogRepository {
    fun observeWeek(weekId: String): Flow<List<DailyHealth>>

    /** Stores [days] in the week (replacing those dates); writes nothing when nothing changed. */
    suspend fun record(weekId: String, days: List<DailyHealth>)
}

interface WeeklyReviewRepository {
    fun observeReview(weekId: String): Flow<WeeklyReview?>
    suspend fun getReview(weekId: String): WeeklyReview?
    suspend fun upsert(review: WeeklyReview)
    /** The most recent week that has a submitted review, or null. Drives the "time for a review" prompt. */
    suspend fun lastSubmittedWeekId(): String?
}
