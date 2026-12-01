package com.adamfoerster.mdhabits.core.platform

import com.adamfoerster.mdhabits.core.settings.AppSettings
import com.adamfoerster.mdhabits.core.data.storage.VaultFileSystem
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile

/**
 * iOS [VaultFileSystem] backed by NSFileManager. Uses [AppSettings.vaultRef] as the vault path
 * when the user has picked a folder (the ref is read on every call so a pick mid-session takes
 * effect immediately); until then it falls back to `Documents/MdHabits`, which the user can expose
 * in the Files app. Security-scoped bookmark support arrives with the real iOS folder picker.
 */
@OptIn(ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
class IosVaultFileSystem(private val settings: AppSettings) : VaultFileSystem {

    private fun root(): String =
        settings.vaultRef?.takeIf { it.startsWith("/") }
            ?: (documentsPath() + "/MdHabits")

    private fun documentsPath(): String =
        NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true)
            .firstOrNull() as? String ?: NSFileManager.defaultManager.currentDirectoryPath

    override suspend fun list(dir: String): List<String> = withContext(Dispatchers.IO) {
        val names = NSFileManager.defaultManager
            .contentsOfDirectoryAtPath("${root()}/$dir", null)
            .orEmpty()
        names.filterIsInstance<String>().filter { it.endsWith(".md") }
    }

    override suspend fun listModified(dir: String): Map<String, Long>? = withContext(Dispatchers.IO) {
        val folder = "${root()}/$dir"
        val manager = NSFileManager.defaultManager
        val names = manager.contentsOfDirectoryAtPath(folder, null) ?: return@withContext null
        names.filterIsInstance<String>().filter { it.endsWith(".md") }.associateWith { name ->
            val date = manager.attributesOfItemAtPath("$folder/$name", null)
                ?.get(NSFileModificationDate) as? NSDate
            date?.let { (it.timeIntervalSince1970 * 1000).toLong() } ?: 0L
        }
    }

    override suspend fun read(dir: String, name: String): String? = withContext(Dispatchers.IO) {
        NSString.stringWithContentsOfFile(
            "${root()}/$dir/$name", encoding = NSUTF8StringEncoding, error = null,
        )
    }

    override suspend fun write(dir: String, name: String, content: String): Unit =
        withContext(Dispatchers.IO) {
            val folder = "${root()}/$dir"
            NSFileManager.defaultManager.createDirectoryAtPath(
                folder,
                withIntermediateDirectories = true,
                attributes = null,
                error = null,
            )
            @Suppress("CAST_NEVER_SUCCEEDS")
            (content as NSString).writeToFile(
                "$folder/$name",
                atomically = true,
                encoding = NSUTF8StringEncoding,
                error = null,
            )
        }

    override suspend fun delete(dir: String, name: String): Unit = withContext(Dispatchers.IO) {
        NSFileManager.defaultManager.removeItemAtPath("${root()}/$dir/$name", error = null)
    }

    override suspend fun listIn(ref: String, dir: String): List<String> = withContext(Dispatchers.IO) {
        withScopedAccess(ref) { path ->
            NSFileManager.defaultManager
                .contentsOfDirectoryAtPath("$path/$dir", null)
                .orEmpty()
                .filterIsInstance<String>()
                .filter { it.endsWith(".md") }
        }.orEmpty()
    }

    override suspend fun readIn(ref: String, dir: String, name: String): String? =
        withContext(Dispatchers.IO) {
            withScopedAccess(ref) { path ->
                NSString.stringWithContentsOfFile(
                    "$path/$dir/$name", encoding = NSUTF8StringEncoding, error = null,
                )
            }
        }

    /**
     * Resolves [ref] to a filesystem path and runs [block] against it. A plain absolute path
     * (this app's own sandbox) is used as-is; a `"bookmark:<base64>"` ref (a folder outside this
     * app's sandbox, picked via [IosVaultPicker]) is resolved to a security-scoped [NSURL] and
     * wrapped in start/stopAccessingSecurityScopedResource for the duration of [block].
     */
    private fun <T> withScopedAccess(ref: String, block: (String) -> T): T? = when {
        ref.startsWith("/") -> block(ref)
        ref.startsWith(BOOKMARK_PREFIX) -> {
            val data = NSData.create(base64EncodedString = ref.removePrefix(BOOKMARK_PREFIX), options = 0uL)
            val url = data?.let {
                NSURL.URLByResolvingBookmarkData(
                    it, options = 0uL, relativeToURL = null, bookmarkDataIsStale = null, error = null,
                )
            }
            if (url == null) {
                null
            } else {
                val granted = url.startAccessingSecurityScopedResource()
                try {
                    block(url.path ?: return null)
                } finally {
                    if (granted) url.stopAccessingSecurityScopedResource()
                }
            }
        }
        else -> null
    }

    private companion object {
        const val BOOKMARK_PREFIX = "bookmark:"
    }
}
