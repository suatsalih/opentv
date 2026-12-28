package app.opentv

import android.app.ActivityManager.RunningAppProcessInfo
import android.app.ApplicationExitInfo
import app.opentv.core.CrashReport
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashReportTest {
    private val onScreen = RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    private val background = RunningAppProcessInfo.IMPORTANCE_CACHED

    @Test
    fun `background kills are not crashes`() {
        assertFalse(CrashReport.isUnexpected(ApplicationExitInfo.REASON_SIGNALED, background))
        assertFalse(CrashReport.isUnexpected(ApplicationExitInfo.REASON_LOW_MEMORY, background))
        assertFalse(
            CrashReport.isUnexpected(
                ApplicationExitInfo.REASON_SIGNALED,
                RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE,
            ),
        )
    }

    @Test
    fun `kills while on screen are reported`() {
        assertTrue(CrashReport.isUnexpected(ApplicationExitInfo.REASON_SIGNALED, onScreen))
        assertTrue(CrashReport.isUnexpected(ApplicationExitInfo.REASON_LOW_MEMORY, onScreen))
    }

    @Test
    fun `crashes and freezes are always reported`() {
        for (reason in listOf(
            ApplicationExitInfo.REASON_CRASH,
            ApplicationExitInfo.REASON_CRASH_NATIVE,
            ApplicationExitInfo.REASON_ANR,
        )) {
            assertTrue(CrashReport.isUnexpected(reason, background))
        }
    }

    @Test
    fun `a user closing the app is not a crash`() {
        assertFalse(CrashReport.isUnexpected(ApplicationExitInfo.REASON_USER_REQUESTED, onScreen))
    }
}
