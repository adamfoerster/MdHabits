package com.adamfoerster.mdhabits

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Pins the layering rule (feature -> core/domain <- core/data) by scanning the imports of
 * `commonMain`, so it cannot silently regress. `App.kt` and `di/` are the composition root and may
 * import anything.
 */
class LayeringTest {

    private val root = "com.adamfoerster.mdhabits"

    private fun commonMain(): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null) {
            val candidate = File(dir, "shared/src/commonMain/kotlin/${root.replace('.', '/')}")
            if (candidate.isDirectory) return candidate
            dir = dir.parentFile
        }
        fail("commonMain not found")
    }

    private fun imports(folder: String): List<Pair<String, String>> {
        val files = File(commonMain(), folder).walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .toList()
        assertTrue(files.isNotEmpty(), "no .kt under $folder")
        return files.asSequence()
            .flatMap { file ->
                file.readLines().map { it.trim() }
                    .filter { it.startsWith("import ") }
                    .map { file.name to it.removePrefix("import ") }
            }
            .toList()
    }

    @Test
    fun features_and_navigation_do_not_import_core_data() {
        val bad = (imports("feature") + imports("navigation")).filter { (_, i) -> i.startsWith("$root.core.data.") }
        assertTrue(bad.isEmpty(), "features must use domain ports, not core.data: $bad")
    }

    @Test
    fun core_domain_depends_only_on_itself_and_kotlin() {
        val allowed = listOf("kotlin.", "kotlinx.", "$root.core.domain.")
        val bad = imports("core/domain").filter { (_, i) -> allowed.none { i.startsWith(it) } }
        assertTrue(bad.isEmpty(), "core/domain imports outside the allow-list: $bad")
    }
}
