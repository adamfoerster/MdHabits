package com.adamfoerster.mdhabits.core.domain.repository

import kotlinx.coroutines.flow.Flow

/** The localized text of a task reminder, following the user's language (implemented by i18n). */
interface ReminderTexts {
    val reminderBody: Flow<String>
}
