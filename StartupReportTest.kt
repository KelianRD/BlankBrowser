package org.mozilla.fenix

import android.view.ViewGroup
import android.widget.TextView
import mozilla.components.support.test.robolectric.testContext
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StartupReportTest {
    @Test fun recordsOnlyFramesAndDelegates() {
        val original = Thread.getDefaultUncaughtExceptionHandler()
        var delivered = false
        try {
            Thread.setDefaultUncaughtExceptionHandler { _, _ -> delivered = true }
            StartupReport.install(testContext)
            Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(
                Thread.currentThread(), IllegalStateException("private.example/secret"))
            val output = testContext.openFileInput("blank-launch-v4").bufferedReader().use { it.readText() }
            assertTrue(delivered)
            assertTrue(output.contains("IllegalStateException"))
            assertFalse(output.contains("private.example"))
            StartupReport.install(testContext)
            assertFalse(testContext.openFileInput("blank-launch-v4").bufferedReader().use { it.readText() }.contains("IllegalStateException"))
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(original)
        }
    }

    @Test fun reportOpensWithoutBrowser() {
        val activity = Robolectric.buildActivity(StartupReport::class.java).setup().get()
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        val scroll = content.getChildAt(0) as ViewGroup
        assertTrue((scroll.getChildAt(0) as TextView).text.startsWith("Blank Browser"))
    }

    @Test fun nativeReportFiltersPathsMessagesAndOtherThreads() {
        // Android tombstone with two threads, a private path and an abort message.
        val encoded = "MCpSBAgLGAFyD3ByaXZhdGUuZXhhbXBsZYIBFghjEhIiEAi0JDILbGlib3RoZXIuc2+CASIIKhIeIhwItCQyFy9kYXRhL3ByaXZhdGUvbGlieHVsLnNv"
        val bytes = java.util.Base64.getDecoder().decode(encoded)
        assertEquals("Signal 11 / code 1\nlibxul.so +0x1234\n", NativeReport.decode(bytes.inputStream()))
    }
}
