package com.adamfoerster.mdhabits.core.domain.repository

/** Writes the points diagnostic report into the vault (implemented by the data layer). */
interface PointsReportWriter {
    /** Where the vault really is, to tell the user which folder to look in. */
    val location: String

    /** Writes the report and returns its path relative to the vault root; throws if it didn't land. */
    suspend fun write(): String
}
