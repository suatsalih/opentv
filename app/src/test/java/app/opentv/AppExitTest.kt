package app.opentv

import app.opentv.core.AppExit
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AppExitTest {
    // One test: AppExit is process-wide state. The test looper is paused, so nothing exits.
    @Test
    fun `ends only when closed with nothing left to do`() {
        AppExit.activityCreated()
        AppExit.activityDestroyed(finishing = false)
        assertFalse("rebuilt, not closed", AppExit.mayEnd())

        // Reopened before the old screen is destroyed.
        AppExit.activityCreated()
        AppExit.activityCreated()
        AppExit.activityDestroyed(finishing = true)
        assertFalse(AppExit.mayEnd())

        AppExit.setRecording(true)
        AppExit.hold()
        AppExit.activityDestroyed(finishing = true)
        assertFalse(AppExit.mayEnd())
        AppExit.setRecording(false)
        assertFalse("alarm still being handled", AppExit.mayEnd())
        AppExit.release()
        assertTrue(AppExit.mayEnd())

        AppExit.activityCreated()
        assertFalse(AppExit.mayEnd())
    }
}
