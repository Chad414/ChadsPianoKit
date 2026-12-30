package com.chad.pianokit

import android.app.Application
import android.content.Context
import android.content.Intent
import android.util.Log

class PracticeApplication : Application() {
    internal val tracking by lazy { PracticeTracking(this) }
}

internal class PracticeTracking(private val context: Context) {
    val practice = PracticeStore(context)
    val midi = PianoMidi(context, practice::record, ::devicesChanged)
    val play by lazy { PlaySession(context) }

    private val lifecycle = PracticeTrackingLifecycle()
    private var serviceRequested = false
    private var service: PracticeTrackingService? = null

    fun activityStarted() {
        lifecycle.activityStarted()
        practice.refresh()
        midi.start()
        startIfEligible()
    }

    fun activityStopped() {
        lifecycle.activityStopped()
        closeIfUnused()
    }

    fun serviceStarted(instance: PracticeTrackingService) {
        serviceRequested = false
        service = instance
    }

    fun serviceDestroyed(instance: PracticeTrackingService) {
        if (service !== instance) return
        service = null
        closeIfUnused()
        startIfEligible()
    }

    fun stopInBackground() {
        lifecycle.pauseBackground()
        practice.endSession()
    }

    private fun devicesChanged() {
        val connected = midi.deviceNames.isNotEmpty()
        lifecycle.devicesChanged(connected)
        if (connected) {
            startIfEligible()
        } else {
            practice.endSession()
            service?.finishTracking()
        }
    }

    private fun startIfEligible() {
        if (!lifecycle.canStartBackground || serviceRequested || service != null) return
        serviceRequested = true
        try {
            context.startForegroundService(Intent(context, PracticeTrackingService::class.java))
        } catch (e: IllegalStateException) {
            serviceRequested = false
            Log.w("PracticeTracking", "Android did not allow starting background practice", e)
        }
    }

    private fun closeIfUnused() {
        if (!lifecycle.isVisible && !serviceRequested && service == null) {
            midi.close()
            lifecycle.devicesChanged(false)
            practice.endSession()
        }
    }
}
