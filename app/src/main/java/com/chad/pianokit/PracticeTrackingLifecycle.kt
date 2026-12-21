package com.chad.pianokit

internal class PracticeTrackingLifecycle {
    private var activities = 0
    private var connected = false
    private var paused = false

    val isVisible: Boolean get() = activities > 0
    val canStartBackground: Boolean get() = isVisible && connected && !paused

    fun activityStarted() {
        if (!isVisible) paused = false
        activities++
    }

    fun activityStopped() {
        activities--
    }

    fun devicesChanged(connected: Boolean) {
        this.connected = connected
        if (!connected) paused = false
    }

    fun pauseBackground() {
        paused = true
    }
}
