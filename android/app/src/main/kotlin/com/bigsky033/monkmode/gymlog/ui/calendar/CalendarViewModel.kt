package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.EndedRest
import com.bigsky033.monkmode.gymlog.data.FinishedWorkouts
import com.bigsky033.monkmode.gymlog.data.RestTimer
import com.bigsky033.monkmode.gymlog.data.RestTimerState
import com.bigsky033.monkmode.gymlog.data.RoutineStore
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.readOrNull
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.ValueColumn
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.addSet
import com.bigsky033.monkmode.gymlog.domain.changeLabel
import com.bigsky033.monkmode.gymlog.domain.changeNote
import com.bigsky033.monkmode.gymlog.domain.changeNoteOfEntry
import com.bigsky033.monkmode.gymlog.domain.changeNoteOfSet
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.distinctLabels
import com.bigsky033.monkmode.gymlog.domain.entryToContinue
import com.bigsky033.monkmode.gymlog.domain.finish
import com.bigsky033.monkmode.gymlog.domain.finishForgotten
import com.bigsky033.monkmode.gymlog.domain.labelsOf
import com.bigsky033.monkmode.gymlog.domain.markWarmUp
import com.bigsky033.monkmode.gymlog.domain.moveDown
import com.bigsky033.monkmode.gymlog.domain.moveUp
import com.bigsky033.monkmode.gymlog.domain.performedSets
import com.bigsky033.monkmode.gymlog.domain.removeEntry
import com.bigsky033.monkmode.gymlog.domain.removeSet
import com.bigsky033.monkmode.gymlog.domain.reopen
import com.bigsky033.monkmode.gymlog.domain.swap
import com.bigsky033.monkmode.gymlog.domain.switchUnit
import com.bigsky033.monkmode.gymlog.domain.tick
import com.bigsky033.monkmode.gymlog.domain.toRoutine
import com.bigsky033.monkmode.gymlog.domain.untick
import com.bigsky033.monkmode.gymlog.ui.Message
import com.bigsky033.monkmode.gymlog.ui.routines.RoutineNameDraft
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CalendarState {
    /** While the database is read. */
    data object Loading : CalendarState

    /** What the selected date shows. */
    sealed interface OfDate : CalendarState {
        val date: LocalDate

        /** Above the Workout. In the same state, so that both change at once. */
        val calendar: CalendarDays
    }

    data class NoWorkout(
        override val date: LocalDate,
        override val calendar: CalendarDays,
        /** What the user can start with, in their order. */
        val routines: List<RoutineChoice>
    ) : OfDate

    data class Logging(
        override val date: LocalDate,
        override val calendar: CalendarDays,
        val entries: List<EntryState>,
        /** About the whole day. */
        val note: String,
        /** Whether the user is choosing an Exercise to add. */
        val isAdding: Boolean,
        /** What the user can add as a whole, in their order. */
        val routines: List<RoutineChoice>
    ) : OfDate

    /** The Workout is finished. */
    data class Reading(
        override val date: LocalDate,
        override val calendar: CalendarDays,
        val entries: List<EntryState>,
        /** About the whole day. */
        val note: String
    ) : OfDate
}

data class EntryState(val entry: WorkoutEntry, val exercise: Exercise, val isOpen: Boolean)

/** A [routine] that the user can choose, with its [exercises], also the hidden ones. */
data class RoutineChoice(val routine: Routine, val exercises: List<Exercise>)

/** In one value, so that the Routines always have their Exercises. */
private class Choices(val exercises: List<Exercise>, routines: List<Routine>) {
    private val byId = exercises.associateBy { it.id }
    val routines = routines.map { routine ->
        RoutineChoice(routine, routine.entries.mapNotNull { byId[it.exerciseId] }.distinct())
    }
}

/** What the user wants to see of the calendar. */
private data class CalendarView(
    /** The whole month, or one week. Null when it follows from the Workout. */
    val wantsMonth: Boolean? = null,
    /** The month that the user looks at, without a selected date there. Null for the one of the selected date. */
    val otherMonth: YearMonth? = null
)

/** In one value, so that nobody sees half of a change. */
private data class OnScreen(
    /** Null until the app has chosen a date. */
    val shown: ShownWorkout?,
    /** It never changes at midnight by itself, only when the app or the user chooses a date. */
    val today: LocalDate,
    val view: CalendarView
)

/** A [message] that can come late, because it waits for the database. Its Undo brings back the Workouts [forUndo]. */
private class LateMessage(val message: Message, val forUndo: List<Workout> = emptyList())

private val Workout?.isInProgress get() = this != null && !finished

/** Long enough to look something up in another app. */
private val ChosenDateStays = Duration.ofMinutes(5)

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val saved: SavedStateHandle,
    private val workouts: WorkoutStore,
    catalog: CatalogStore,
    private val routines: RoutineStore,
    private val timer: RestTimer,
    private val finished: FinishedWorkouts,
    private val clock: Clock
) : ViewModel() {
    /** The date for which the user is choosing an Exercise to add. */
    private val addingTo = saved.getMutableStateFlow<LocalDate?>("addingTo", null)
    private val openEntryId = saved.getMutableStateFlow<String?>("openEntry", null)

    /** The date on screen when the user has gone there. Null when the app has chosen it, and always for today. */
    private val chosenDate = saved.getMutableStateFlow<LocalDate?>("chosenDate", null)

    /** When the user went to another screen or app, in milliseconds since 1970. */
    private val leftAt = saved.getMutableStateFlow("leftAt", 0L)

    private val onScreen = MutableStateFlow(
        OnScreen(
            shown = null,
            today = LocalDate.now(clock),
            view = CalendarView(saved["wantsMonth"], saved["otherMonth"])
        )
    )
    private val shown get() = onScreen.value.shown
    private val view get() = onScreen.value.view

    private var following: Job? = null
    private var moving: Job? = null

    /** The date that [moving] leads to, if it is known already. */
    private var destination: LocalDate? = null

    /** The date that comes next, or else the one on screen. So the second of two quick taps goes on from the first. */
    private val latestDate: LocalDate?
        get() = destination.takeIf { moving?.isActive == true } ?: shown?.date

    /** What [view] becomes as soon as [moving] is done. */
    private var nextView = view

    /** Such as [latestDate]. So nothing that the user does during a slow move is taken back at its end. */
    private val latestView: CalendarView
        get() = if (moving?.isActive == true) nextView else view

    /** Null while the database is read. Shared by all dates, so that the next one does not wait for it. */
    private val choices = combine(catalog.observeAll(), routines.observeAll(), ::Choices)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Null while the database is read. */
    private val workoutDates = workouts.observeDates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<CalendarState> = onScreen
        .flatMapLatest {
            it.shown?.let { shown -> stateOf(shown, it.today, it.view) } ?: emptyFlow()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CalendarState.Loading)

    private fun stateOf(
        shown: ShownWorkout,
        today: LocalDate,
        view: CalendarView
    ): Flow<CalendarState.OfDate> = combine(
        shown.workout,
        choices.filterNotNull(),
        openEntryId,
        addingTo,
        workoutDates.filterNotNull()
    ) { workout, choices, openEntryId, addingTo, workoutDates ->
        val date = shown.date
        val calendar = calendarDays(
            selected = date,
            today = today,
            workoutDates = workoutDates,
            isMonth = view.wantsMonth ?: !workout.isInProgress,
            month = view.otherMonth ?: YearMonth.from(date)
        )
        val entries = workout?.let { entries(it, choices.exercises, openEntryId) }.orEmpty()
        when {
            workout == null -> CalendarState.NoWorkout(date, calendar, choices.routines)

            workout.finished -> CalendarState.Reading(date, calendar, entries, workout.note)

            else -> CalendarState.Logging(
                date = date,
                calendar = calendar,
                entries = entries,
                note = workout.note,
                isAdding = addingTo == date,
                routines = choices.routines
            )
        }
    }

    private val mutableMessage = MutableStateFlow<Message?>(null)

    /** Apart from [state], because it comes and goes by itself. */
    val message: StateFlow<Message?> = mutableMessage.asStateFlow()

    /** What to say as soon as the Undo of the [message] ends. */
    private val waiting = mutableListOf<LateMessage>()

    /**
     * Says it instead of the last [message]. The Undo of that one ends, and so nothing has to wait for it any more, but
     * for what the new one brings back. Without a new one, it is the turn of the first one that is [waiting].
     */
    private fun say(message: Message?, forUndo: List<Workout> = emptyList()) {
        val next = if (message == null) waiting.removeFirstOrNull() else null
        if (next != null) return say(next)
        mutableMessage.value = message
        setForUndo(forUndo)
    }

    private fun say(next: LateMessage) {
        lastLate = next.message
        say(next.message, next.forUndo)
    }

    /** When the user can undo something newer by then, this has to wait. Otherwise that Undo would be lost without a word. */
    private fun sayLate(next: LateMessage) {
        if (message.value?.undo == null) return say(next)
        waiting += next
        setForUndo(forUndo)
    }

    /** Ends every Undo, also those that are [waiting], because nobody sees the screen any more. */
    private fun sayNothing() {
        waiting.clear()
        say(null)
    }

    /** What the Undo of the [message] brings back. */
    private var forUndo = emptyList<Workout>()

    /** The Exercises of what is [waiting] count as used, too. */
    private fun setForUndo(before: List<Workout>) {
        forUndo = before
        workouts.setForUndo(before + waiting.flatMap { it.forUndo })
    }

    private fun entries(
        workout: Workout,
        exercises: List<Exercise>,
        openEntryId: String?
    ): List<EntryState> {
        val byId = exercises.associateBy { it.id }
        // A new Exercise can be in the Workout a moment before the catalog has brought it
        return workout.entries.mapNotNull { entry ->
            byId[entry.exerciseId]?.let { EntryState(entry, it, isOpen = entry.id == openEntryId) }
        }
    }

    private var isInSight = false
    private var isInFront = false

    /**
     * Chooses the date, as soon as the user can see the screen. Never later, so it does not change under their hands. A
     * date that the user has chosen stays for a short time.
     *
     * A back gesture on another screen shows this one below. When the user lets go of it, only [goOutOfSight] follows.
     * Otherwise [comeToFront] does.
     */
    fun comeInSight() {
        if (isInSight) return
        isInSight = true
        val isBackSoon = isBackSoon()
        // At once, and also when the date on screen has to stay. Otherwise it would count as just chosen the next time.
        val chosen = chosenDate.value?.takeIf { isBackSoon }
        chosenDate.value = chosen
        move(newView = if (isBackSoon) latestView else CalendarView()) {
            // First, because a Workout that is saved only now goes on
            val isShown = shown?.saveAll() != false && showDateToLogOn(chosen)
            if (!isShown) renewToday()
        }
    }

    private suspend fun showDateToLogOn(chosen: LocalDate?): Boolean {
        // Without an answer, it could be today or yesterday
        val date = chosen ?: readOrNull { workouts.currentDate() }
        if (date == null) sayNotRead()
        return date != null && show(date)
    }

    /**
     * The user is here, and not only looking during a back gesture. Finishes the Workouts that they have forgotten.
     *
     * Android also calls this after the phone was turned. Without [leave] before it, nothing happens.
     */
    fun comeToFront(): Job {
        comeInSight()
        val wasAway = !isInFront
        isInFront = true
        return viewModelScope.launch { if (wasAway) finishForgotten() }
    }

    private suspend fun finishForgotten() {
        // First, because the one on screen is left alone. The user can have moved on meanwhile.
        while (moving?.isActive == true) moving?.join()
        // When the database could not be read, nobody knows which one has to be left alone
        val date = shown?.date ?: return
        workouts.finishForgotten(onScreen = date).onSuccess {
            // Every time. The last Workout in progress can also have gone with an import, or just before Android has
            // ended the app.
            val rest = stopRestTimerWhenOver()
            // Those with nothing ticked are deleted, and not finished
            if (it.any { workout -> workout.finishForgotten() != null }) finished.addForgotten()
            if (it.isNotEmpty()) {
                offerToBringBack(forgottenText(it), it, rest, after = Workout::finishForgotten)
            }
        }
    }

    /** The last [LateMessage] that was said. It can be about any date. */
    private var lastLate: Message? = null

    /** Says the [text]. Its Undo does [bringBack]. */
    private fun offerToBringBack(
        @StringRes text: Int,
        before: List<Workout>,
        rest: EndedRest,
        after: (Workout) -> Workout?
    ) {
        val undo = { bringBack(text, before, rest, after) }
        sayLate(LateMessage(Message(text, undo), forUndo = before))
    }

    /**
     * Undo for Workouts that are not on screen. They come back as they were [before], and so does the [rest] that has ended
     * with them. When it cannot be saved, it is offered again with the same [text]. When one is not as the change has left
     * it, which [after] says, that one stays, and the user is told.
     *
     * The user can have gone to one of these dates to look. What they have changed there is newer, also when it is not saved
     * yet.
     */
    private fun bringBack(
        @StringRes text: Int,
        before: List<Workout>,
        rest: EndedRest,
        after: (Workout) -> Workout?
    ) {
        saveAgain()
        undoneBehind = shown?.takeIf { here -> before.any { it.date == here.date } }?.workout?.value
        // Undispatched, so that it is in the queue before the app does anything else
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            workouts.bringBack(before, after)
                .onSuccess { broughtBack ->
                    val here = broughtBack.find { it.date == shown?.date }
                    if (here != null) openAnEntry(here)
                    if (broughtBack != before) sayLate(cannotUndo())
                    // Until the screen has what came back. That can also be the same as before, so nothing else tells.
                    if (here != null) shown?.load()
                    undoneBehind = null
                }
                .onFailure {
                    undoneBehind = null
                    offerToBringBack(text, before, rest, after)
                }
        }
        goOnWithRest(rest)
    }

    /**
     * The Workout that was on screen when the user has tapped an Undo for its date. As long as it is still there, the screen
     * does not know yet what has come back.
     */
    private var undoneBehind: Workout? = null

    /**
     * Right behind a change of the Workout on screen, which was [before]. If an Undo is not on screen yet, the change takes
     * it away again, because all of the Workout is saved as it is on screen.
     */
    private fun tellOfLostUndo(before: Workout?) {
        if (before == null || before !== undoneBehind) return
        undoneBehind = null
        sayLate(cannotUndo())
    }

    private fun cannotUndo() = LateMessage(Message(R.string.forgotten_changed))

    private fun isBackSoon(): Boolean {
        val away = Duration.between(Instant.ofEpochMilli(leftAt.value), clock.instant())
        // Below zero, the clock was changed meanwhile, and nobody knows how long it was
        return !away.isNegative && away < ChosenDateStays
    }

    /** Shows another [date], because the user wants to see it. */
    fun goTo(date: LocalDate): Job = goTo(date, latestView.copy(otherMonth = null))

    /**
     * Every way of the user to another date leads through this. The Workout on screen is saved first. When that fails, or
     * when the one of the new [date] cannot be read, the screen stays where it is. Otherwise, it also stays on the new [date]
     * while the user is away for a short time.
     */
    private fun goTo(date: LocalDate, newView: CalendarView): Job {
        // Any other Undo is for the date so far. But to see what has become of a Workout elsewhere, the user goes there.
        val isLeaving = date != shown?.date
        if (isLeaving && message.value != lastLate) say(null)
        return move(newView, to = date) { choose(date) }
    }

    fun goToToday(): Job = goTo(LocalDate.now(clock), CalendarView())

    /** Shows the last Workout before the date on screen, if there is one. */
    fun goToPreviousWorkout() = goToWorkout { lastBefore(it) }

    /** Shows the first Workout after the date on screen, if there is one. */
    fun goToNextWorkout() = goToWorkout { firstAfter(it) }

    private fun goToWorkout(find: List<LocalDate>.(from: LocalDate) -> LocalDate?) {
        val next = latestDate?.let { workoutDates.value?.find(it) }
        if (next != null) goTo(next) else saveAgain()
    }

    /** When the date on screen has to stay, the calendar stays as it is, too. */
    private suspend fun choose(date: LocalDate) {
        if (show(date)) {
            chosenDate.value = date.takeIf { it != onScreen.value.today }
        } else {
            renewToday()
        }
    }

    /** The date on screen had to stay. It may not be today any more, and the screen has to tell. */
    private fun renewToday() = update(onScreen.value.copy(today = LocalDate.now(clock)))

    private val isMonthShown: Boolean
        get() = view.wantsMonth ?: !shown?.workout?.value.isInProgress

    /** Switches between the month and the week of the selected date. */
    fun switchCalendar() {
        change(CalendarView(wantsMonth = !isMonthShown))
        saveAgain()
    }

    /** Lets the Workout decide again what the calendar shows. */
    private fun resetCalendar() = change(CalendarView())

    /** Shows the [new] one at once, and also after the move that is going on. */
    private fun change(new: CalendarView) {
        nextView = new
        update(onScreen.value.copy(view = new))
    }

    /** The [CalendarView] is there again after Android has ended the app. */
    private fun update(new: OnScreen) {
        onScreen.value = new
        saved["wantsMonth"] = new.view.wantsMonth
        saved["otherMonth"] = new.view.otherMonth
    }

    /**
     * Goes this many [pages] on, or back when they are negative. In the month view, the user only looks at another
     * month. In the week view, a page leads to the same weekday, and the week view stays.
     */
    fun turnCalendar(pages: Long) {
        val date = latestDate ?: return
        if (isMonthShown) {
            val month = (latestView.otherMonth ?: YearMonth.from(date)).plusMonths(pages)
            // The date that comes next can have a Workout in progress, which would show its week
            val wantsMonth = if (moving?.isActive == true) true else view.wantsMonth
            change(CalendarView(wantsMonth, otherMonth = month))
            saveAgain()
        } else {
            goTo(date.plusWeeks(pages), CalendarView(wantsMonth = false))
        }
    }

    /**
     * The user goes to another screen or app. It is the last chance to save what could not be saved before.
     *
     * Undo ends here. As long as it is offered, the Exercises that it brings back count as used on every screen.
     */
    fun leave() {
        isInSight = false
        isInFront = false
        leftAt.value = clock.millis()
        sayNothing()
        saveAgain()
    }

    /** Nobody can see the screen any more. If it is still in front, the phone was only turned. */
    fun goOutOfSight() {
        if (!isInFront) isInSight = false
    }

    /** What is still not saved is lost now, and so is Undo. They must not hold on to their Exercises any more. */
    override fun onCleared() {
        shown?.let { workouts.setUnsaved(null, screen = it) }
        sayNothing()
    }

    /**
     * Does something only after a failed write. Every change does the same by itself, and most other actions of the user
     * call this. So what they see is saved soon after that is possible again. The few that do not call it, such as
     * [stopAdding], or [finish] when nothing is ticked, leave it to the next one.
     */
    private fun saveAgain() {
        // Undispatched, so that it is in the queue before the app does anything else
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) { shown?.save() }
    }

    /**
     * Does what can lead to another date, and to the [newView] of the calendar. Only the last one counts, also when an
     * earlier one takes longer.
     */
    private fun move(newView: CalendarView, to: LocalDate? = null, block: suspend () -> Unit): Job {
        moving?.cancel()
        destination = to
        nextView = newView
        return viewModelScope.launch { block() }.also { moving = it }
    }

    /**
     * Shows the [date], together with the [nextView] of the calendar.
     *
     * False when the Workout on screen still cannot be saved. That one stays then, because it is nowhere else. It also stays
     * when the one of the [date] cannot be read, because the screen would say that there is none.
     */
    private suspend fun show(date: LocalDate): Boolean {
        val next =
            if (shown?.date == date) null else ShownWorkout(date, workouts, viewModelScope)
        if (next?.load() == false) {
            sayNotRead()
            return false
        }
        // Last, so that nothing can change any more before the next one is there. Most often, all is saved already.
        if (shown?.saveAll() == false) return false
        if (next != null) {
            // The search was open for another date. After a restart on the same one, it opens again.
            if (addingTo.value != date) addingTo.value = null
            following?.cancel()
            following = viewModelScope.launch { next.follow() }
        }
        val nowShown = next ?: shown
        // Also on the same date, because the open one can have gone with its Exercise meanwhile
        openAnEntry(nowShown?.workout?.value)
        update(OnScreen(nowShown, LocalDate.now(clock), nextView))
        if (message.value?.text == R.string.log_not_read) say(null)
        return true
    }

    /** The next try comes when the user is back in the app, or chooses a date. An Undo is worth more than this. */
    private fun sayNotRead() {
        if (message.value?.undo == null) say(Message(R.string.log_not_read))
    }

    /** The one that was open last, if the [workout] still has it. */
    private fun openAnEntry(workout: Workout?) {
        if (workout?.entries.orEmpty().none { it.id == openEntryId.value }) {
            openEntryId.value = workout?.entryToContinue()?.id
        }
    }

    private var starting: Job? = null

    /** Starts a Workout, and then lets the user choose the first Exercise. */
    fun startEmpty() = startOn { date ->
        workouts.edit(date) { it ?: Workout(date) }.onSuccess { before ->
            choose(date)
            // The screen may not have known of a finished one. It is only shown then.
            if (before?.finished != true) startAdding()
        }
    }

    /** Starts a Workout with the entries of a Routine, and opens the first one. */
    fun start(choice: RoutineChoice) = startOn { date ->
        choose(date)
        val earlier = fillInCandidates(choice.exercises, before = date)
        // Asked again, because the screen may not know yet of one that has come meanwhile. That one stays.
        workouts.edit(date) { it }.onSuccess { saved ->
            if (saved == null && shown?.date == date) {
                val workout = Workout(date).add(choice.routine, choice.exercises, earlier)
                replaceWithUndo(workout, R.string.calendar_started)
                openEntryId.value = workout.entries.firstOrNull()?.id
            }
        }
    }

    /**
     * Lets [start] begin a Workout on the date that the user has chosen, or else today. Midnight can have passed since the
     * app has chosen the date. Nothing starts on a date in the future.
     */
    private fun startOn(start: suspend (LocalDate) -> Unit) {
        if (starting?.isActive == true) return
        // The Undo of a deleted Workout would take away the new one. What is waiting comes after the start, because the
        // Undo of a Routine would take its place at once.
        mutableMessage.value = null
        setForUndo(emptyList())
        starting = move(newView = CalendarView()) {
            // Such as that the last Workout was deleted. On the same date, the new one would be the old one again, and
            // on another date, the old one would come back.
            if (shown?.saveAll() != false) {
                val today = LocalDate.now(clock)
                val date = chosenDate.value ?: today
                if (date <= today) start(date)
            }
            if (message.value == null) say(null)
        }
    }

    fun startAdding() {
        addingTo.value = shown?.date
        saveAgain()
    }

    fun stopAdding() {
        addingTo.value = null
    }

    /** When they cannot be read, it is as if the [exercises] were never done. So the user can log in any case. */
    private suspend fun fillInCandidates(exercises: List<Exercise>, before: LocalDate) =
        readOrNull { workouts.fillInCandidates(exercises.map { it.id }.toSet(), before) }.orEmpty()

    /**
     * Looks up what new entries with the [exercises] start with, and only then lets [add] put them into the Workout. So
     * they come a moment after the tap, but with their numbers. None appears or changes later, under the finger of the
     * user. Every entry that is added to a Workout on screen has to come this way. Only [start] looks that up itself,
     * because there is no Workout yet.
     *
     * When the user has finished the Workout, deleted it or gone to another date by then, nothing is added.
     */
    private fun fillIn(
        exercises: List<Exercise>,
        add: (before: Workout, earlier: List<WorkoutEntry>) -> Unit
    ): Job = viewModelScope.launch {
        val shown = shown ?: return@launch
        val wasFinished = shown.workout.value?.finished
        val earlier = fillInCandidates(exercises, before = shown.date)
        // Again, because the user can have changed it meanwhile
        val before = shown.workout.value ?: return@launch
        val isThere = onScreen.value.shown == shown && before.finished == wasFinished
        if (isThere) add(before, earlier)
    }

    /** Adds an entry, and opens it. */
    fun add(exercise: Exercise) = fillIn(listOf(exercise)) { _, earlier ->
        // Without any entry when the Exercise was deleted a moment ago
        openEntryId.value =
            changeAlsoFinished { it.add(exercise, earlier) }?.entries?.lastOrNull()?.id
    }

    /** Adds the entries of a Routine below the others, and opens the first one. */
    fun add(choice: RoutineChoice) = fillIn(choice.exercises) { before, earlier ->
        // A second tap can come right after Finish
        if (!before.finished) {
            val after = before.add(choice.routine, choice.exercises, earlier)
            replaceWithUndo(after, R.string.logging_routine_added)
            after.entries.getOrNull(before.entries.size)?.let { openEntryId.value = it.id }
        }
    }

    fun open(entryId: String) {
        openEntryId.value = entryId
        saveAgain()
    }

    fun addSet(entryId: String) {
        change { it.addSet(entryId) }
    }

    fun markWarmUp(setId: String, warmUp: Boolean) {
        change { it.markWarmUp(setId, warmUp) }
    }

    /** The Set Labels of the other Sets with the Exercise: first those on screen, and then the latest ones. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun usedLabels(exerciseId: String, setId: String): Flow<List<String>> =
        onScreen.mapNotNull { it.shown }.distinctUntilChanged().flatMapLatest { shown ->
            combine(
                shown.workout,
                workouts.observeLabels(exerciseId, exceptDate = shown.date)
            ) { workout, others ->
                val onScreen = workout?.labelsOf(exerciseId, exceptSetId = setId).orEmpty()
                (onScreen + others).distinctLabels()
            }
        }

    /** If the [label] is one of the [used] ones, it gets their spelling. */
    fun changeLabel(setId: String, label: String, used: List<String>) {
        change { it.changeLabel(setId, label, used) }
    }

    fun changeNoteOfSet(setId: String, note: String) {
        change { it.changeNoteOfSet(setId, note) }
    }

    /** Switches the Sets without a tick. No number may have the focus, because it would stay as it is on screen. */
    fun switchUnit(entryId: String, column: ValueColumn) {
        change { it.switchUnit(entryId, column) }
    }

    fun changeValue(setId: String, column: ValueColumn, text: String) {
        change { it.changeValue(setId, column, column.type.parse(text)) }
    }

    /** False when a required value of the [exercise] is missing. The Set then stays without a tick. */
    fun tick(setId: String, exercise: Exercise): Boolean {
        val workout = change { it.tick(setId, exercise) } ?: return false
        return workout.entries.any { entry -> entry.sets.any { it.id == setId && it.performed } }
    }

    fun untick(setId: String) {
        change { it.untick(setId) }
    }

    fun changeNoteOfEntry(entryId: String, note: String) {
        change { it.changeNoteOfEntry(entryId, note) }
    }

    /**
     * Changes the note about the whole [date]. Right after another date was chosen, a key can still come from the field
     * of the last one. The IDs of entries and Sets prevent this for their notes.
     */
    fun changeNote(date: LocalDate, note: String) {
        if (shown?.date == date) change { it.changeNote(note) }
    }

    /**
     * Apart from [state], because it changes each second. Null while the file is read. Nothing counts while nobody looks.
     */
    val restTimer: StateFlow<RestTimerState?> =
        timer.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    fun startRestTimer() {
        saveAgain()
        changeRestTimer { start() }
    }

    fun stopRestTimer() {
        saveAgain()
        changeRestTimer { stop() }
    }

    private fun changeRestTimer(change: suspend RestTimer.() -> Unit) {
        // Undispatched, so that it is in the queue before the app does anything else. So what the user did last counts.
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) { timer.change() }
    }

    /** Right behind a change that can end the last Workout in progress. Undo gives the result to [goOnWithRest]. */
    private fun stopRestTimerWhenOver() = EndedRest().also { changeRestTimer { stopWhenOver(it) } }

    /** Right behind an Undo. That can come before the [rest] has even ended, and also fail. */
    private fun goOnWithRest(rest: EndedRest) = changeRestTimer { goOn(rest) }

    fun moveUp(entryId: String) {
        change { it.moveUp(entryId) }
    }

    fun moveDown(entryId: String) {
        change { it.moveDown(entryId) }
    }

    fun removeEntry(entryId: String) = takeAway { it.removeEntry(entryId) }

    /** Swaps the entry for a new one with the [exercise], and opens that one. */
    fun swap(entryId: String, exercise: Exercise) = fillIn(listOf(exercise)) { before, earlier ->
        // Its new Sets are open, and a finished Workout has none
        if (before.finished) return@fillIn
        val after = before.swap(entryId, exercise, earlier)
        replaceWithUndo(after, R.string.logging_entry_swapped)
        val new = after.entries.find { entry -> before.entries.none { it.id == entry.id } }
        if (new != null) openEntryId.value = new.id
    }

    /** Deletes the Set. An entry goes together with its only one. */
    fun deleteSet(setId: String) = takeAway { it.removeSet(setId) }

    /** Takes away a Set or an entry. If the open one goes, the next one opens, or else the new last one. */
    private fun takeAway(change: (Workout) -> Workout) {
        val before = shown?.workout?.value ?: return
        val after = change(before)
        val gone = before.entries.indexOfFirst { entry -> after.entries.none { it.id == entry.id } }
        if (gone < 0) return replaceWithUndo(after, R.string.logging_set_deleted)
        replaceWithUndo(after, R.string.logging_entry_removed)
        if (before.entries[gone].id == openEntryId.value) {
            openEntryId.value = (after.entries.getOrNull(gone) ?: after.entries.lastOrNull())?.id
        }
    }

    /** For each Set with fields on screen, what shows the user a required number that is missing right now. */
    private val showMissing = mutableMapOf<String, () -> Boolean>()

    /**
     * Tells how to ask the fields of a Set for a required number that is missing. Only they know it: when the user
     * empties one in a ticked Set, the Workout keeps the old number. If there is one, [showMissing] scrolls to it, and
     * returns true.
     */
    fun showFields(setId: String, showMissing: () -> Boolean) {
        this.showMissing[setId] = showMissing
    }

    fun hideFields(setId: String) {
        showMissing.remove(setId)
    }

    /**
     * Leaves only what is ticked, for reading. When nothing is ticked, it only says so.
     *
     * False when a ticked Set misses a number on screen. Nothing changes then, because the user would not see what is
     * stored. The field should keep the focus.
     */
    fun finish(): Boolean {
        val workout = shown?.workout?.value ?: return true
        val ticked = workout.performedSets
        val isNumberMissing = ticked.any { showMissing[it.id]?.invoke() == true }
        when {
            ticked.isEmpty() -> say(Message(R.string.finish_nothing_ticked))

            isNumberMissing -> say(Message(R.string.finish_number_missing))

            else -> {
                replaceWithUndo(workout.finish(), R.string.finish_done)
                // Not for the second of two quick taps
                if (!workout.finished) finished.add()
                resetCalendar()
            }
        }
        return !isNumberMissing
    }

    /** Shows a finished Workout in the logging view again. */
    fun edit() {
        openAnEntry(changeAlsoFinished { it.reopen() })
        resetCalendar()
    }

    /** Deletes the Workout of the [date] that the user was asked about. */
    fun delete(date: LocalDate) {
        if (shown?.date == date) replaceWithUndo(null, R.string.delete_done)
    }

    /** The name of a new Routine from the finished Workout on screen. */
    val newRoutine = RoutineNameDraft(saved)

    /** Saves the finished Workout of the [date] as a new Routine. The Workout stays as it is. */
    fun saveAsRoutine(date: LocalDate) {
        saveAgain()
        val workout = shown?.takeIf { it.date == date }?.workout?.value ?: return
        if (!workout.finished) return
        val routine = workout.toRoutine(newRoutine.startSaving() ?: return)
        // Undispatched, so that it is in the queue before the app does anything else
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            routines.add(routine)
                .onSuccess { newRoutine.markSaved(routine.id) }
                .onFailure { newRoutine.markNotSaved() }
        }
    }

    /** Says that there is a new Routine, as soon as the user sees the Workout again. */
    fun tellOfNewRoutine() = say(Message(R.string.workout_saved_as_routine))

    fun undo(message: Message) {
        // The second of two quick taps finds nothing, and neither does one that comes after a change
        if (mutableMessage.value != message) return
        message.undo?.invoke()
        // Only now, because until here the Exercises were used by nothing else. If it has failed by now, there is a new
        // message already, and that one stays.
        closeMessage(message)
    }

    fun closeMessage(message: Message) {
        // Without a date on screen, the message is all that the user sees. It stays until there is one.
        if (shown != null && mutableMessage.value == message) say(null)
    }

    /** Changes the Workout in progress. Right after Finish, a quick tap can still come from the logging view. */
    private fun change(change: (Workout) -> Workout): Workout? =
        changeAlsoFinished { if (it.finished) it else change(it) }

    private fun changeAlsoFinished(change: (Workout) -> Workout): Workout? {
        val before = shown?.workout?.value
        val after = shown?.change(change)
        if (after != before) {
            // Its Undo would take away this change, too. But what the user is told about a lost Undo stays while they type.
            if (message.value?.text != R.string.forgotten_changed) say(null)
            tellOfLostUndo(before)
        }
        return after
    }

    /**
     * For a change that the user may want to take back. Without [after], the whole Workout goes. The [text] says what
     * happened.
     *
     * Every Undo for the Workout on screen starts here, and is a change back to the one from before. The next change ends
     * it, and so does [leave].
     *
     * Undo also opens the entry that is open now. So whoever opens another one does it after this.
     */
    private fun replaceWithUndo(after: Workout?, @StringRes text: Int) {
        val shown = shown ?: return
        val before = shown.workout.value
        if (after == before) return saveAgain()
        addingTo.value = null
        setForUndo(listOfNotNull(before))
        shown.replace(after)
        val rest = stopRestTimerWhenOver()
        val openBefore = openEntryId.value
        mutableMessage.value = Message(
            text,
            undo = {
                // Without one from before, there is nothing to bring back on any date. Only the new one goes again.
                if (before == null || onScreen.value.shown == shown) {
                    shown.replace(before)
                    openEntryId.value = openBefore
                    // Without the new Workout, nobody is resting any more
                    if (before == null) stopRestTimerWhenOver() else goOnWithRest(rest)
                } else {
                    // The change came during a slow move to another date. There, nobody would save it again.
                    bringBack(text, listOf(before), rest) { after }
                }
            }
        )
        tellOfLostUndo(before)
    }
}
