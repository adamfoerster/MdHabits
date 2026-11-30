package com.adamfoerster.mdhabits.core.data.storage

/**
 * Minimal file access to the user's vault folder, implemented per platform (Android SAF tree /
 * plain files; iOS NSFileManager). Paths are a single subdirectory level ([dir]) plus a file
 * [name], which is all the Markdown layout needs.
 *
 * Implementations must be resilient: a missing folder or revoked permission should surface as an
 * empty list / null read rather than an exception, so the app keeps working and re-syncs when
 * access returns.
 */
interface VaultFileSystem {
    /**
     * Where the notes really live right now, for diagnostics: the picked folder, or the app-private
     * fallback when none is set. Empty when the platform can't say.
     */
    val rootDescription: String get() = ""

    /** Names of the `.md` files directly inside [dir], or empty if the folder doesn't exist. */
    suspend fun list(dir: String): List<String>

    /**
     * The `.md` files directly inside [dir] mapped to their last-modified time (epoch millis), or
     * null when the folder doesn't exist or can't be read. Null — not empty — is what tells "the
     * vault is unreachable right now" apart from "every note was deleted", so a refresh never
     * wipes the loaded data because of a transient access failure.
     */
    suspend fun listModified(dir: String): Map<String, Long>?

    /** The text content of `dir/name`, or null if it doesn't exist or can't be read. */
    suspend fun read(dir: String, name: String): String?

    /** Writes (creating or truncating) `dir/name`, creating [dir] if needed. */
    suspend fun write(dir: String, name: String, content: String)

    /** Deletes `dir/name` if it exists. */
    suspend fun delete(dir: String, name: String)

    /** Like [list], but against the folder referenced by [ref] instead of the persisted vault. */
    suspend fun listIn(ref: String, dir: String): List<String>

    /** Like [read], but against the folder referenced by [ref] instead of the persisted vault. */
    suspend fun readIn(ref: String, dir: String, name: String): String?

    /**
     * Waits until every write and delete accepted so far has reached the files. A no-op for the
     * platform implementations, which write synchronously; [CachedVaultFileSystem] writes in the
     * background and needs this before the vault folder changes (see [VaultMigrator]).
     */
    suspend fun flush() = Unit

    companion object {
        /**
         * The last-modified stamp [listModified] reports for a note whose write is still pending:
         * the same value [com.adamfoerster.mdhabits.core.data.markdown.FolderStamps] records for the
         * app's own writes, so a note waiting to be written is never re-read over its newer
         * in-memory version.
         */
        const val PENDING_STAMP = -1L
    }
}
