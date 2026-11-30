package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.releasenotes.ReleaseNotes
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.fail

class VersionAgreementTest {

    private fun repoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").exists()) return dir
            dir = dir.parentFile
        }
        fail("repo root not found")
    }

    private fun read(path: String): String {
        val f = File(repoRoot(), path)
        if (!f.exists()) fail("$path not found")
        return f.readText()
    }

    private fun appVersion(): String {
        val line = read("gradle.properties").lines()
            .map { it.trim() }
            .firstOrNull { it.startsWith("app.version") && !it.startsWith("#") }
            ?: fail("app.version missing from gradle.properties")
        val value = line.substringAfter("=").trim()
        if (!Regex("""^\d+\.\d+\.\d+$""").matches(value)) fail("app.version malformed: '$value'")
        return value
    }

    private fun versionCode(version: String): Int {
        val (ma, mi, pa) = version.split(".").map { it.toInt() }
        return ma * 10_000 + mi * 100 + pa
    }

    @Test
    fun gradlePropertiesDeclaresAppVersion() {
        assertEquals(true, Regex("""^\d+\.\d+\.\d+$""").matches(appVersion()))
    }

    @Test
    fun versionCodeHelperIsPinned() {
        assertEquals(3001, versionCode("0.30.1"))
        assertEquals(10203, versionCode("1.2.3"))
    }

    @Test
    fun changelogNewestHeadingMatchesAppVersion() {
        val heading = Regex("""(?m)^## \[(\d+\.\d+\.\d+)] - \d{4}-\d{2}-\d{2}""").find(read("CHANGELOG.md"))?.groupValues?.get(1)
            ?: fail("no version heading in CHANGELOG.md")
        assertEquals(appVersion(), heading)
    }

    @Test
    fun iosProjectMatchesAppVersionAndCode() {
        val pbx = read("iosApp/iosApp.xcodeproj/project.pbxproj")
        val marketing = Regex("""MARKETING_VERSION = ([^;]+);""").findAll(pbx).map { it.groupValues[1].trim() }.toList()
        val codes = Regex("""CURRENT_PROJECT_VERSION = ([^;]+);""").findAll(pbx).map { it.groupValues[1].trim() }.toList()
        val version = appVersion()
        assertEquals(listOf(version, version), marketing)
        val code = versionCode(version).toString()
        assertEquals(listOf(code, code), codes)
    }

    @Test
    fun latestReleaseNoteMatchesAppVersion() {
        assertEquals(appVersion(), ReleaseNotes.all.first().version)
    }

    @Test
    fun noHandWrittenVersionLiterals() {
        val android = read("androidApp/build.gradle.kts")
        val desktop = read("desktopApp/build.gradle.kts")
        assertFalse(Regex("""versionName\s*=\s*"""").containsMatchIn(android), "versionName literal in androidApp")
        assertFalse(Regex("""versionCode\s*=\s*\d""").containsMatchIn(android), "versionCode literal in androidApp")
        assertFalse(Regex("""appVersion\s*=\s*"\d""").containsMatchIn(desktop), "appVersion literal in desktopApp")
    }
}
