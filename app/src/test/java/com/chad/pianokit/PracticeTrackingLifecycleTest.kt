package com.chad.pianokit

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeTrackingLifecycleTest {
    @Test fun backgroundServiceCanOnlyStartWithAnActivityAndADevice() {
        val lifecycle = PracticeTrackingLifecycle()
        assertFalse(lifecycle.canStartBackground)
        lifecycle.activityStarted()
        assertFalse(lifecycle.canStartBackground)
        lifecycle.devicesChanged(true)
        assertTrue(lifecycle.canStartBackground)
        lifecycle.activityStopped()
        assertFalse(lifecycle.canStartBackground)
        lifecycle.activityStarted()
        assertTrue(lifecycle.canStartBackground)
        lifecycle.devicesChanged(false)
        assertFalse(lifecycle.canStartBackground)
    }

    @Test fun stopDoesNotAutoRestartForTheSameAttachmentWhileVisible() {
        val lifecycle = PracticeTrackingLifecycle()
        lifecycle.activityStarted()
        lifecycle.devicesChanged(true)
        lifecycle.pauseBackground()
        lifecycle.devicesChanged(true)
        assertFalse(lifecycle.canStartBackground)
        lifecycle.devicesChanged(false)
        lifecycle.devicesChanged(true)
        assertTrue(lifecycle.canStartBackground)
    }

    @Test fun reopeningTheAppResumesBackgroundTrackingAfterStop() {
        val lifecycle = PracticeTrackingLifecycle()
        lifecycle.activityStarted()
        lifecycle.devicesChanged(true)
        lifecycle.pauseBackground()
        lifecycle.activityStarted()
        assertFalse(lifecycle.canStartBackground)
        lifecycle.activityStopped()
        lifecycle.activityStopped()
        lifecycle.activityStarted()
        assertTrue(lifecycle.canStartBackground)
    }
}
