package com.adamfoerster.mdhabits.core.domain.repository

import com.adamfoerster.mdhabits.core.domain.model.VaultSelection

/** Peeks into a picked folder, before it is persisted as the vault (implemented by the data layer). */
interface VaultInspection {
    /** True when [selection] already holds an annual theme note, i.e. it is an existing vault. */
    suspend fun hasAnnualTheme(selection: VaultSelection): Boolean
}
