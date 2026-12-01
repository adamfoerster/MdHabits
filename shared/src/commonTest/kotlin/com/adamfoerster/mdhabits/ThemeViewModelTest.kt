package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.data.repo.InMemoryPointsLedgerRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryThemeRepository
import com.adamfoerster.mdhabits.core.domain.model.AnnualTheme
import com.adamfoerster.mdhabits.core.domain.model.Objective
import com.adamfoerster.mdhabits.core.domain.model.PointsSource
import com.adamfoerster.mdhabits.core.domain.usecase.AchieveObjectiveUseCase
import com.adamfoerster.mdhabits.feature.theme.ThemeAction
import com.adamfoerster.mdhabits.feature.theme.ThemeEvent
import com.adamfoerster.mdhabits.feature.theme.ThemeViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ThemeViewModelTest : MainDispatcherTest() {

    private val themes = InMemoryThemeRepository()
    private val ledger = InMemoryPointsLedgerRepository()

    private fun viewModel() = ThemeViewModel(
        themeRepository = themes,
        achieveObjective = AchieveObjectiveUseCase(themes, ledger, fixedClock(), TimeZone.UTC),
        weekCalculator = fixedWeekCalculator(),
    )

    private fun TestScope.collectEvents(vm: ThemeViewModel): List<ThemeEvent> {
        val events = mutableListOf<ThemeEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }
        return events
    }

    private fun ThemeViewModel.click(id: String) =
        onAction(ThemeAction.OnObjectiveClick(state.value.theme!!.objectives.first { it.id == id }))

    private suspend fun seed2026() = themes.upsertTheme(
        AnnualTheme(
            id = "th1", year = 2026, name = "Saúde",
            objectives = listOf(
                Objective("o1", "Correr 10k", 40),
                Objective("o2", "Ler 12 livros", 30),
            ),
        ),
    )

    @Test
    fun exposesTheCurrentYearsTheme() = runTest {
        seed2026()
        val vm = viewModel()
        keepHot(vm.state)

        assertEquals(2026, vm.state.value.year)
        val theme = assertNotNull(vm.state.value.theme)
        assertEquals("Saúde", theme.name)
        assertEquals(listOf("o1", "o2"), theme.objectives.map { it.id })
    }

    @Test
    fun themeIsNullWhenOnlyAnotherYearExists() = runTest {
        themes.upsertTheme(AnnualTheme(id = "th0", year = 2025, name = "Antigo"))
        val vm = viewModel()
        keepHot(vm.state)

        assertNull(vm.state.value.theme)
    }

    @Test
    fun achievingAnObjectiveAppendsItsPointsAndStampsTheDay() = runTest {
        seed2026()
        val vm = viewModel()
        keepHot(vm.state)
        val emitted = collectEvents(vm)

        vm.click("o1")

        assertEquals(listOf(ThemeEvent.ObjectiveAchieved("Correr 10k", 40)), emitted)
        val events = ledger.eventsForWeek("2026-W27")
        assertEquals(1, events.size)
        assertEquals(PointsSource.OBJECTIVE, events[0].source)
        assertEquals("o1", events[0].refId)
        assertEquals("Correr 10k", events[0].label)
        assertEquals(40, events[0].delta)
        val o1 = themes.getTheme(2026)!!.objectives.first { it.id == "o1" }
        assertEquals(true, o1.achieved)
        assertEquals(LocalDate(2026, 7, 2), o1.achievedOn)
        assertEquals(40, ledger.currentBalance())
    }

    @Test
    fun unAchievingAnObjectiveReversesItsPoints() = runTest {
        seed2026()
        val vm = viewModel()
        keepHot(vm.state)
        val emitted = collectEvents(vm)
        vm.click("o1")

        // The copy the screen would hold after the first toggle (achieved = true).
        vm.click("o1")

        assertEquals(1, emitted.size)

        val events = ledger.eventsForWeek("2026-W27")
        assertEquals(2, events.size)
        assertEquals(-40, events.last().delta)
        val o1 = themes.getTheme(2026)!!.objectives.first { it.id == "o1" }
        assertEquals(false, o1.achieved)
        assertNull(o1.achievedOn)
        assertEquals(0, ledger.currentBalance())
    }
}
