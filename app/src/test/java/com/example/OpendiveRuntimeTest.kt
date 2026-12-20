package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.service.SkyDiveSessionController
import com.example.voice.VoiceIoManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import android.os.Looper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OpendiveRuntimeTest {

    @Test
    fun appName_isOpendive() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Opendive", context.getString(R.string.app_name))
    }

    @Test
    fun ensureFirebaseInitialized_succeedsFromResources() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = ensureFirebaseInitialized(context)
        assertNotNull("Expected FirebaseApp to initialize from compiled resources", app)
    }

    @Test
    fun voiceIoManager_handlesStartWithoutPermissionSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var errorSeen = ""
        val manager = VoiceIoManager(
            context = context,
            onRmsChanged = {},
            onPartialTranscript = {},
            onFinalTranscript = {},
            onListeningStateChanged = {},
            onError = { errorSeen = it },
        )
        manager.startListening()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Expected permission error message instead of crash", errorSeen.isNotBlank())
        manager.release()
    }

    @Test
    fun sessionController_toggleCursorAndClearMarksWork() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val controller = SkyDiveSessionController.getInstance(context)
        controller.clearMarks()
        assertFalse(controller.state.value.cursor.visible)
        controller.toggleCursor()
        assertTrue(controller.state.value.cursor.visible)
        controller.clearMarks()
        assertFalse(controller.state.value.cursor.visible)
    }
}
