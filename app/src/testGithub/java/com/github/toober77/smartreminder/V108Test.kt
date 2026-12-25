package com.github.toober77.smartreminder

import com.github.toober77.smartreminder.update.MiniJson
import com.github.toober77.smartreminder.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V108Test {
    @Test fun version_numericComparison() {
        assertTrue(UpdateChecker.compare("1.0.10", "1.0.9") > 0)
        assertTrue(UpdateChecker.compare("1.0.9", "1.0.8") > 0)
        assertTrue(UpdateChecker.compare("1.0.8", "1.0.10") < 0)
        assertEquals(0, UpdateChecker.compare("1.0", "1.0.0"))
        assertTrue(UpdateChecker.compare("1.1.0", "1.0.99") > 0)
        assertTrue(UpdateChecker.compare("2.0", "1.99.99") > 0)
    }

    @Test fun version_vPrefixAndSuffix() {
        assertTrue(UpdateChecker.isNewer("v1.0.10", "1.0.9"))
        assertTrue(UpdateChecker.isNewer("V1.0.9", "v1.0.8"))
        assertFalse(UpdateChecker.isNewer("v1.0.8", "1.0.8"))
        assertFalse(UpdateChecker.isNewer("v1.0.7", "1.0.8"))
        assertEquals(0, UpdateChecker.compare("v1.0.8-beta", "1.0.8"))
    }

    @Test fun version_invalidFormatsNeverReportNewer() {
        assertNull(UpdateChecker.parseVersion(null))
        assertNull(UpdateChecker.parseVersion(""))
        assertNull(UpdateChecker.parseVersion("latest"))
        assertNull(UpdateChecker.parseVersion("1.0.x"))
        assertNull(UpdateChecker.parseVersion("1..2"))
        assertFalse(UpdateChecker.isNewer("latest", "1.0.8"))
        assertFalse(UpdateChecker.isNewer(null, "1.0.8"))
    }

    private fun release(assets: String, tag: String = "v1.0.9") =
        """{"tag_name":"$tag","html_url":"https://github.com/toober77/SmartReminder/releases/tag/$tag","assets":[$assets]}"""

    private fun asset(name: String, url: String = "https://github.com/toober77/SmartReminder/releases/download/v1.0.9/$name") =
        """{"name":"$name","browser_download_url":"$url","size":1234}"""

    @Test fun release_parsesTagPageAndApk() {
        val r = UpdateChecker.parseRelease(release(asset("SmartReminder-v1.0.9.apk")))!!
        assertEquals("v1.0.9", r.tag)
        assertEquals("v1.0.9", r.display)
        assertEquals("https://github.com/toober77/SmartReminder/releases/download/v1.0.9/SmartReminder-v1.0.9.apk", r.apkUrl)
        assertEquals("https://github.com/toober77/SmartReminder/releases/tag/v1.0.9", r.pageUrl)
        assertEquals(1234L, r.apkSize)
    }

    @Test fun release_prefersSmartReminderApkAmongMultiple() {
        val assets = listOf(
            asset("other.apk"),
            asset("notes.txt"),
            asset("SmartReminder-v1.0.9.apk"),
            asset("zzz.apk"),
        ).joinToString(",")
        val r = UpdateChecker.parseRelease(release(assets))!!
        assertTrue(r.apkUrl!!.endsWith("/SmartReminder-v1.0.9.apk"))
    }

    @Test fun release_ignoresNonApkAndFallsBackToFirstApk() {
        val r = UpdateChecker.parseRelease(release(listOf(asset("mapping.txt"), asset("app-release.apk")).joinToString(",")))!!
        assertTrue(r.apkUrl!!.endsWith("/app-release.apk"))
        val none = UpdateChecker.parseRelease(release(asset("mapping.txt")))!!
        assertNull(none.apkUrl)
    }

    @Test fun release_rejectsBadJsonOrBadTag() {
        assertNull(UpdateChecker.parseRelease("not json"))
        assertNull(UpdateChecker.parseRelease("{}"))
        assertNull(UpdateChecker.parseRelease(release(asset("SmartReminder-v1.0.9.apk"), tag = "nightly")))
        assertNull(UpdateChecker.parseRelease("[1,2]"))
    }

    @Test fun miniJson_handlesEscapesAndNested() {
        val o = MiniJson.obj(MiniJson.parseOrNull("""{"a":"x\ny\u0041","b":[1,{"c":null}],"d":true}"""))!!
        assertEquals("x\nyA", o["a"])
        assertEquals(true, o["d"])
    }

    @Test fun autoCheck_throttledToOncePerDay() {
        val day = UpdateChecker.DAY_MS
        val now = 1_800_000_000_000L
        assertTrue(UpdateChecker.shouldAutoCheck(0L, now))
        assertFalse(UpdateChecker.shouldAutoCheck(now - 1000L, now))
        assertFalse(UpdateChecker.shouldAutoCheck(now - day + 1, now))
        assertTrue(UpdateChecker.shouldAutoCheck(now - day, now))
        assertTrue(UpdateChecker.shouldAutoCheck(now - 3 * day, now))
        // 時鐘倒退時允許再檢查
        assertTrue(UpdateChecker.shouldAutoCheck(now + day, now))
    }
}
