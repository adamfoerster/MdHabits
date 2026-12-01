package com.adamfoerster.mdhabits.core.presentation

import com.adamfoerster.mdhabits.core.domain.model.VaultSelection

/**
 * Launches the OS folder picker and persists access. Implemented per platform (Android SAF tree
 * picker; iOS document picker + security-scoped bookmark). Returns null if the user cancels.
 */
interface VaultPicker {
    suspend fun pickVault(): VaultSelection?
}
