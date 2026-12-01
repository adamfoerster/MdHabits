package com.adamfoerster.mdhabits.core.domain.repository

import com.adamfoerster.mdhabits.core.domain.model.VaultSelection

/**
 * Points the app at a newly picked vault folder without losing notes (implemented by the data layer).
 *
 * Contract: the vault file system resolves the storage root from the settings on every call, so the
 * selection must be persisted BEFORE anything is written, otherwise the notes land in the previous
 * root. [migrateTo] flushes pending writes, snapshots every note under the current root, switches
 * the settings to the new folder, copies the snapshot over, and flushes again. Notes already present
 * in the new folder win: picking an existing vault never overwrites its content.
 */
interface VaultMigration {
    suspend fun migrateTo(selection: VaultSelection)
}
