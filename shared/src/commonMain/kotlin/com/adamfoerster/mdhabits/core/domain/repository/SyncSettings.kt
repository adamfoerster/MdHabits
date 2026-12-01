package com.adamfoerster.mdhabits.core.domain.repository

/** The slice of the app settings the mdPrayer sync reads. */
interface MdPrayerSettings {
    /** Whether the optional mdPrayer sync is turned on. */
    val mdPrayerEnabled: Boolean

    /** Platform reference to the mdPrayer folder (Android tree Uri string / iOS bookmark). */
    val mdPrayerFolderRef: String?

    /** Id of the task mdPrayer completions are applied to. */
    val mdPrayerLinkedTaskId: String?
}

/** The slice of the app settings the health sync reads. */
interface HealthSettings {
    /** Whether the optional health integration (Health Connect on Android) is turned on. */
    val healthConnectEnabled: Boolean
}
