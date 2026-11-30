package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.data.markdown.MarkdownWeekStore
import com.adamfoerster.mdhabits.core.data.markdown.PointsReport
import com.adamfoerster.mdhabits.core.data.repo.InMemoryTaskRepository
import com.adamfoerster.mdhabits.core.data.storage.VaultFileSystem
import com.adamfoerster.mdhabits.feature.settings.DiagnosticsAction
import com.adamfoerster.mdhabits.feature.settings.DiagnosticsEvent
import com.adamfoerster.mdhabits.feature.settings.DiagnosticsViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
private fun TestScope.collectReports(vm: DiagnosticsViewModel): List<String?> {
    val results = mutableListOf<String?>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
        vm.events.collect { results += (it as DiagnosticsEvent.PointsReportWritten).location }
    }
    return results
}

class DiagnosticsViewModelTest : MainDispatcherTest() {
    private val weeks = fixedWeekCalculator()

    private fun viewModel(vault: VaultFileSystem) = DiagnosticsViewModel(
        PointsReport(
            vault, MarkdownWeekStore(vault, weeks), InMemoryTaskRepository(), FakeAppSettings(),
            FakeAppInfo(), weeks, fixedClock(), TimeZone.UTC,
        ),
    )

    @Test
    fun reportsJustThePathWhenTheVaultHasNoLocation() = runTest {
        val vm = viewModel(FakeVaultFileSystem())
        val results = collectReports(vm)

        vm.onAction(DiagnosticsAction.OnPointsReportClick)

        assertEquals(listOf<String?>("diagnostics/points-report-20260702-120000-test-phone-os-1.md"), results)
    }

    @Test
    fun prefixesThePathWithTheVaultLocation() = runTest {
        val base = FakeVaultFileSystem()
        val located = object : VaultFileSystem by base {
            override val rootDescription = "picked folder primary:Sync/MdHabits"
        }
        val vm = viewModel(located)
        val results = collectReports(vm)

        vm.onAction(DiagnosticsAction.OnPointsReportClick)

        assertEquals(
            listOf<String?>(
                "picked folder primary:Sync/MdHabits\ndiagnostics/points-report-20260702-120000-test-phone-os-1.md",
            ),
            results,
        )
    }

    @Test
    fun waitsForACollectorBeforeEmitting() = runTest {
        val vm = viewModel(FakeVaultFileSystem())

        vm.onAction(DiagnosticsAction.OnPointsReportClick)
        testScheduler.runCurrent()
        val results = collectReports(vm)
        testScheduler.runCurrent()

        assertEquals(
            listOf<String?>("diagnostics/points-report-20260702-120000-test-phone-os-1.md"),
            results,
        )
    }

    @Test
    fun reportsNullExactlyOnceWhenWritingFails() = runTest {
        val base = FakeVaultFileSystem()
        val dropping = object : VaultFileSystem by base {
            override suspend fun write(dir: String, name: String, content: String) {
                if (dir != "diagnostics") base.write(dir, name, content)
            }
        }
        val vm = viewModel(dropping)
        val results = collectReports(vm)

        vm.onAction(DiagnosticsAction.OnPointsReportClick)

        assertEquals(listOf<String?>(null), results)
    }
}
