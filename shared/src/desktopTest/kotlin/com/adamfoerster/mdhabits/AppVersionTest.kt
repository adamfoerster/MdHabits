package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.releasenotes.ReleaseNotes
import com.adamfoerster.mdhabits.core.platform.DesktopAppInfo
import kotlin.test.Test
import kotlin.test.assertEquals

class AppVersionTest {

    @Test
    fun generatedNameMatchesLatestReleaseNote() {
        assertEquals(ReleaseNotes.all.first().version, AppVersion.NAME)
    }

    @Test
    fun generatedCodeIsMajorMinorPatchPacked() {
        val (ma, mi, pa) = AppVersion.NAME.split(".").map { it.toInt() }
        assertEquals(ma * 10_000 + mi * 100 + pa, AppVersion.CODE)
    }

    @Test
    fun desktopAppInfoReportsVersionWithoutSystemProperty() {
        System.clearProperty("mdhabits.version")
        assertEquals(AppVersion.NAME, DesktopAppInfo().version)
    }
}
