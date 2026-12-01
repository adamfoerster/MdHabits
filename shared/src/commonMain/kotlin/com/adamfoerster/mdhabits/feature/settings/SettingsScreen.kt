package com.adamfoerster.mdhabits.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adamfoerster.mdhabits.core.i18n.LocalStrings
import com.adamfoerster.mdhabits.core.presentation.ObserveAsEvents
import com.adamfoerster.mdhabits.core.releasenotes.ReleaseNotes
import com.adamfoerster.mdhabits.core.designsystem.components.ReleaseNotesSheet
import com.adamfoerster.mdhabits.core.designsystem.components.CalendarIcon
import com.adamfoerster.mdhabits.core.designsystem.components.Chevron
import com.adamfoerster.mdhabits.core.designsystem.components.DownloadIcon
import com.adamfoerster.mdhabits.core.designsystem.components.FolderIcon
import com.adamfoerster.mdhabits.core.designsystem.components.GearIcon
import com.adamfoerster.mdhabits.core.designsystem.components.HeartIcon
import com.adamfoerster.mdhabits.core.designsystem.components.Kicker
import com.adamfoerster.mdhabits.core.designsystem.components.LanguageSelector
import com.adamfoerster.mdhabits.core.designsystem.components.PaperSwitch
import com.adamfoerster.mdhabits.core.designsystem.components.PaperToast
import com.adamfoerster.mdhabits.core.designsystem.components.PencilIcon
import com.adamfoerster.mdhabits.core.designsystem.components.SectionLabel
import com.adamfoerster.mdhabits.core.designsystem.components.StarIcon
import com.adamfoerster.mdhabits.core.designsystem.components.TaskPickerSheet
import com.adamfoerster.mdhabits.core.designsystem.components.handStyle
import com.adamfoerster.mdhabits.core.designsystem.components.paperCard
import com.adamfoerster.mdhabits.core.designsystem.components.paperClick
import com.adamfoerster.mdhabits.core.designsystem.components.rememberToastState
import com.adamfoerster.mdhabits.core.designsystem.components.sansStyle
import com.adamfoerster.mdhabits.core.designsystem.theme.Paper
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SettingsRoot(
    onOpenTheme: () -> Unit,
    viewModel: SettingsViewModel = koinViewModel(),
    diagnostics: DiagnosticsViewModel = koinViewModel(),
) {
    val strings = LocalStrings.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toast = rememberToastState()

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is SettingsEvent.MdPrayerFolderPicked -> when (event.result) {
                MdPrayerFolderResult.NotFound -> toast.show(strings.settings.mdPrayerNotFound)
                is MdPrayerFolderResult.Linked -> Unit
                MdPrayerFolderResult.Cancelled -> Unit
            }
            SettingsEvent.MdPrayerSynced -> toast.show(strings.settings.mdPrayerSyncSuccess)
            is SettingsEvent.HealthToggled -> when (event.result) {
                HealthEnableResult.NotInstalled -> toast.show(strings.settings.healthNotInstalled)
                HealthEnableResult.Denied -> toast.show(strings.settings.healthDenied)
                HealthEnableResult.Enabled -> toast.show(strings.settings.healthSyncSuccess)
            }
            SettingsEvent.HealthSynced -> toast.show(strings.settings.healthSyncSuccess)
        }
    }
    ObserveAsEvents(diagnostics.events) { event ->
        when (event) {
            is DiagnosticsEvent.PointsReportWritten -> toast.show(
                if (event.location != null) "${strings.settings.pointsReportDone} ${event.location}"
                else strings.settings.pointsReportFailed,
            )
        }
    }

    Box(Modifier.fillMaxSize()) {
        SettingsScreen(
            state = state,
            onAction = { action ->
                when (action) {
                    SettingsAction.OnThemeClick -> onOpenTheme()
                    SettingsAction.OnPointsReportClick -> diagnostics.onAction(DiagnosticsAction.OnPointsReportClick)
                    else -> viewModel.onAction(action)
                }
            },
        )
        PaperToast(toast)
    }
}

@Composable
fun SettingsScreen(state: SettingsState, onAction: (SettingsAction) -> Unit) {
    val strings = LocalStrings.current
    var showTaskPicker by remember { mutableStateOf(false) }
    var showReleaseNotes by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(Paper.bg)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp)) {
                Kicker(strings.tabs.settings)
                Text(strings.settings.title, Modifier.padding(top = 2.dp), style = handStyle(34.sp))
            }

            Column(
                Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // Data
                Column {
                    SectionLabel(strings.settings.data, Modifier.padding(bottom = 8.dp))
                    Column(Modifier.fillMaxWidth().paperCard(radius = 14)) {
                        SettingRow(
                            icon = { FolderIcon() },
                            title = strings.settings.dataFolder,
                            subtitle = state.vaultName ?: strings.onboarding.chooseFolder,
                            trailing = {
                                Text(strings.settings.change, style = sansStyle(13.sp, Paper.accent, FontWeight.SemiBold))
                            },
                            divider = true,
                            onClick = { onAction(SettingsAction.OnDataFolderClick) },
                        )
                        SettingRow(
                            icon = { DownloadIcon() },
                            title = strings.settings.export,
                            subtitle = strings.settings.exportSub,
                        )
                    }
                }
                // mdPrayer
                Column {
                    SectionLabel(strings.settings.mdPrayer, Modifier.padding(bottom = 8.dp))
                    Column(Modifier.fillMaxWidth().paperCard(radius = 14)) {
                        SettingRow(
                            icon = { StarIcon() },
                            title = strings.settings.mdPrayerEnable,
                            subtitle = strings.settings.mdPrayerHelp,
                            trailing = {
                                PaperSwitch(
                                    checked = state.mdPrayerEnabled,
                                    onCheckedChange = { onAction(SettingsAction.OnMdPrayerEnabledChange(it)) },
                                )
                            },
                            divider = state.mdPrayerEnabled,
                        )
                        if (state.mdPrayerEnabled) {
                            SettingRow(
                                icon = { FolderIcon() },
                                title = strings.settings.mdPrayerPickFolder,
                                subtitle = state.mdPrayerFolderName ?: strings.settings.mdPrayerNoFolder,
                                trailing = {
                                    Text(strings.settings.change, style = sansStyle(13.sp, Paper.accent, FontWeight.SemiBold))
                                },
                                divider = true,
                                onClick = { onAction(SettingsAction.OnMdPrayerFolderClick) },
                            )
                            SettingRow(
                                icon = { PencilIcon() },
                                title = strings.settings.mdPrayerTask,
                                subtitle = state.mdPrayerLinkedTaskTitle ?: strings.settings.mdPrayerNoTask,
                                trailing = {
                                    Text(strings.settings.change, style = sansStyle(13.sp, Paper.accent, FontWeight.SemiBold))
                                },
                                divider = state.mdPrayerFolderName != null,
                                onClick = { showTaskPicker = true },
                            )
                            if (state.mdPrayerFolderName != null) {
                                SettingRow(
                                    icon = { GearIcon() },
                                    title = strings.settings.mdPrayerSyncNow,
                                    subtitle = null,
                                    onClick = { onAction(SettingsAction.OnMdPrayerSyncClick) },
                                )
                            }
                        }
                    }
                }
                // Health Connect
                if (state.healthSupported) {
                    Column {
                        SectionLabel(strings.settings.health, Modifier.padding(bottom = 8.dp))
                        Column(Modifier.fillMaxWidth().paperCard(radius = 14)) {
                            SettingRow(
                                icon = { HeartIcon() },
                                title = strings.settings.healthEnable,
                                subtitle = strings.settings.healthHelp,
                                trailing = {
                                    PaperSwitch(
                                        checked = state.healthEnabled,
                                        onCheckedChange = { onAction(SettingsAction.OnHealthEnabledChange(it)) },
                                    )
                                },
                                divider = state.healthEnabled,
                            )
                            if (state.healthEnabled) {
                                SettingRow(
                                    icon = { GearIcon() },
                                    title = strings.settings.healthSyncNow,
                                    subtitle = null,
                                    onClick = { onAction(SettingsAction.OnHealthSyncClick) },
                                )
                            }
                        }
                    }
                }
                // Week
                Column {
                    SectionLabel(strings.settings.week, Modifier.padding(bottom = 8.dp))
                    Column(Modifier.fillMaxWidth().paperCard(radius = 14)) {
                        SettingRow(
                            icon = { CalendarIcon() },
                            title = strings.settings.weekStart,
                            subtitle = null,
                            trailing = {
                                Text("${strings.settings.monday} ›", style = sansStyle(13.sp, Paper.muted, FontWeight.SemiBold))
                            },
                            divider = true,
                        )
                        SettingRow(
                            icon = { PencilIcon() },
                            title = strings.settings.reminder,
                            subtitle = strings.settings.reminderSub,
                            trailing = {
                                Text(strings.settings.active, style = sansStyle(13.sp, Paper.muted, FontWeight.SemiBold))
                            },
                        )
                    }
                }
                // Language
                Column {
                    SectionLabel(strings.settings.language, Modifier.padding(bottom = 8.dp))
                    Box(Modifier.fillMaxWidth().paperCard(radius = 14).padding(16.dp)) {
                        LanguageSelector(selected = state.lang, onSelect = { onAction(SettingsAction.OnLanguageSelect(it)) })
                    }
                }
                // Year
                Column {
                    SectionLabel(strings.settings.year, Modifier.padding(bottom = 8.dp))
                    Column(Modifier.fillMaxWidth().paperCard(radius = 14)) {
                        SettingRow(
                            icon = { StarIcon() },
                            title = strings.settings.annualTheme,
                            subtitle = state.themeName.ifEmpty { strings.themeScreen.noTheme },
                            trailing = { Chevron(left = false, color = Paper.faded, size = 18.dp) },
                            onClick = { onAction(SettingsAction.OnThemeClick) },
                        )
                    }
                }
                // About
                Column {
                    SectionLabel(strings.settings.about, Modifier.padding(bottom = 8.dp))
                    Column(Modifier.fillMaxWidth().paperCard(radius = 14)) {
                        SettingRow(
                            icon = { GearIcon() },
                            title = strings.settings.version,
                            subtitle = null,
                            trailing = {
                                Text(state.version, style = sansStyle(13.sp, Paper.muted, FontWeight.SemiBold))
                            },
                            divider = true,
                        )
                        SettingRow(
                            icon = { StarIcon() },
                            title = ReleaseNotes.settingsButton.get(state.lang),
                            subtitle = null,
                            trailing = { Chevron(left = false, color = Paper.faded, size = 18.dp) },
                            divider = true,
                            onClick = { showReleaseNotes = true },
                        )
                        SettingRow(
                            icon = { DownloadIcon() },
                            title = strings.settings.pointsReport,
                            subtitle = strings.settings.pointsReportSub,
                            onClick = { onAction(SettingsAction.OnPointsReportClick) },
                        )
                    }
                }
            }
        }
    }

    if (showReleaseNotes) {
        ReleaseNotesSheet(
            version = state.version,
            note = ReleaseNotes.forVersion(state.version),
            lang = state.lang,
            onDismiss = { showReleaseNotes = false },
        )
    }

    if (showTaskPicker) {
        TaskPickerSheet(
            title = strings.settings.mdPrayerPickTaskTitle,
            subtitle = strings.settings.mdPrayerPickTaskSub,
            tasks = state.mdPrayerTasks,
            selectedTaskId = state.mdPrayerLinkedTaskId,
            onDismiss = { showTaskPicker = false },
            onSelect = { task ->
                onAction(SettingsAction.OnMdPrayerTaskSelect(task))
                showTaskPicker = false
            },
        )
    }
}

@Composable
private fun SettingRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String?,
    trailing: (@Composable () -> Unit)? = null,
    divider: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.paperClick(onClick = onClick) else Modifier)
            .then(
                if (divider) {
                    Modifier.drawBehind {
                        drawLine(
                            Paper.inset,
                            Offset(0f, size.height),
                            Offset(size.width, size.height),
                            1.dp.toPx(),
                        )
                    }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        icon()
        Column(Modifier.weight(1f)) {
            Text(title, style = sansStyle(14.5.sp, Paper.ink, FontWeight.SemiBold))
            if (subtitle != null) {
                Text(subtitle, style = sansStyle(12.sp, Paper.muted))
            }
        }
        trailing?.invoke()
    }
}
