package com.juniorbp20.reproductor

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.SharedPreferences
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors

/**
 * Filters hardware volume-key events only while this app's player is playing.
 * The user must explicitly enable this service in Android Accessibility settings.
 */
class VolumeButtonAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val presses = mutableMapOf<Int, Press>()
    private lateinit var preferences: SharedPreferences
    private lateinit var audioManager: AudioManager

    private class Press {
        var longPressTriggered = false
        var released = false
        var controller: MediaController? = null
        lateinit var timeout: Runnable
        lateinit var connectController: Runnable
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        preferences = getSharedPreferences(SettingsRepository.PREFS_NAME, MODE_PRIVATE)
        audioManager = getSystemService(AudioManager::class.java)
        serviceInfo = serviceInfo.apply {
            eventTypes = 0
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = cancelPendingPresses(clear = false)

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_VOLUME_UP &&
            event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN
        ) {
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            InputDevice.getDevice(event.deviceId)?.isExternal == true
        ) {
            return false
        }

        return when (event.action) {
            KeyEvent.ACTION_DOWN -> handleKeyDown(event)
            KeyEvent.ACTION_UP -> handleKeyUp(event)
            else -> presses.containsKey(event.keyCode)
        }
    }

    private fun handleKeyDown(event: KeyEvent): Boolean {
        if (event.repeatCount > 0) return presses.containsKey(event.keyCode)
        if (!isFeatureActive()) return false

        presses.remove(event.keyCode)?.let(::releasePress)
        val press = Press()
        presses[event.keyCode] = press
        press.timeout = Runnable {
            if (presses[event.keyCode] !== press) return@Runnable
            press.longPressTriggered = true
            if (isFeatureActive()) {
                press.controller?.let { skipTrack(it, event.keyCode) }
            }
        }
        handler.postDelayed(press.timeout, LONG_PRESS_MS)
        press.connectController = Runnable { connectController(press, event.keyCode) }
        handler.postDelayed(press.connectController, CONNECT_DELAY_MS)
        return true
    }

    private fun connectController(press: Press, keyCode: Int) {
        if (press.released || presses[keyCode] !== press) return
        val future = MediaController.Builder(
            this,
            SessionToken(this, ComponentName(this, PlaybackService::class.java)),
        ).buildAsync()
        future.addListener(
            {
                handler.post {
                    try {
                        val controller = future.get()
                        if (press.released) {
                            controller.release()
                        } else {
                            press.controller = controller
                            if (press.longPressTriggered && isFeatureActive()) {
                                skipTrack(controller, keyCode)
                            }
                        }
                    } catch (error: Exception) {
                        if (press.longPressTriggered) {
                            Log.w(TAG, "Could not connect to the playback session", error)
                        }
                    }
                }
            },
            MoreExecutors.directExecutor(),
        )
    }

    private fun handleKeyUp(event: KeyEvent): Boolean {
        val press = presses.remove(event.keyCode) ?: return false
        if (press.released) return true
        press.released = true
        handler.removeCallbacks(press.timeout)
        handler.removeCallbacks(press.connectController)

        val canceled = event.flags and KeyEvent.FLAG_CANCELED != 0
        if (!press.longPressTriggered && !canceled && isFeatureActive()) {
            val direction = if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                AudioManager.ADJUST_RAISE
            } else {
                AudioManager.ADJUST_LOWER
            }
            audioManager.adjustSuggestedStreamVolume(
                direction,
                AudioManager.USE_DEFAULT_STREAM_TYPE,
                AudioManager.FLAG_SHOW_UI,
            )
        }
        press.controller?.release()
        press.controller = null
        return true
    }

    private fun isFeatureActive(): Boolean =
        preferences.getBoolean(SettingsRepository.KEY_VOLUME_TRACKS, false) &&
            preferences.getBoolean(SettingsRepository.KEY_PLAYING, false)

    private fun skipTrack(controller: MediaController, keyCode: Int) {
        if (!controller.isPlaying) return
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            controller.seekToNextMediaItem()
        } else {
            controller.seekToPreviousMediaItem()
        }
    }

    private fun releasePress(press: Press) {
        press.released = true
        handler.removeCallbacks(press.timeout)
        handler.removeCallbacks(press.connectController)
        press.controller?.release()
        press.controller = null
    }

    private fun cancelPendingPresses(clear: Boolean) {
        presses.values.forEach(::releasePress)
        if (clear) presses.clear()
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        cancelPendingPresses(clear = true)
        return super.onUnbind(intent)
    }

    companion object {
        private const val TAG = "VolumeButtonControl"
        private const val LONG_PRESS_MS = 600L
        private const val CONNECT_DELAY_MS = 250L
    }
}
