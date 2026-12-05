package it.palsoftware.pastiera.inputmethod.mutterboard.voice

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import kotlin.math.abs
import kotlin.math.min

/**
 * Hold the phone to your ear and talk; lower it and the text goes in.
 *
 * The point is how it looks from outside: in public, someone taking a quick
 * call, not someone dictating. So the screen goes dark the way the dialer's
 * does, through the proximity wake lock, which blanks the display without
 * locking the phone and brings it back when the face moves away.
 *
 * Armed only while the keyboard is showing, so there is always a field for the
 * text to land in, and only while the switch in Mutterboard's settings is on.
 *
 * Three things keep a hand or a pocket from starting a recording:
 * - the sensor has to go from far to near after the keyboard appeared, so a
 *   phone already face down or in a pocket never counts;
 * - near has to hold for [RAISE_HOLD_MS];
 * - the phone has to be standing up, which a phone at an ear is and a phone
 *   being typed on, or lying on a table, is not. The accelerometer is only
 *   read while the sensor says near, so typing costs nothing.
 *
 * Lowering the phone only ever ends a dictation this started. One started from
 * the mic button is the user's, and the sensor flicking at it must not stop it.
 */
class RaiseToTalk(
    private val context: Context,
    private val dictation: ExternalDictationController,
) : SensorEventListener {

    private val sensors = context.getSystemService(SensorManager::class.java)
    private val proximity = sensors?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private val accelerometer = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val power = context.getSystemService(PowerManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    private var armed = false
    private var near: Boolean? = null
    private var sawFar = false
    private var ownsDictation = false
    private var nearSince = 0L
    private var gravityZ = Float.NaN
    private var screenOff: PowerManager.WakeLock? = null

    init {
        dictation.onEnded = {
            // Cancelled, hidden or finished some other way while still at the
            // ear: the screen must not stay dark over a dictation that is over.
            if (ownsDictation) {
                ownsDictation = false
                releaseScreen()
            }
        }
    }

    /** The keyboard is showing. */
    fun arm() {
        if (armed) return
        if (ExternalDictation.raiseToTalkEnabled?.invoke(context) != true) return
        val sensor = proximity ?: return
        armed = true
        near = null
        sawFar = false
        sensors?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        Log.d(TAG, "armed")
    }

    /** The keyboard went away, which already stops any recording. */
    fun disarm() {
        if (!armed) return
        armed = false
        sensors?.unregisterListener(this)
        handler.removeCallbacks(raiseCheck)
        handler.removeCallbacks(lowered)
        ownsDictation = false
        releaseScreen()
        Log.d(TAG, "disarmed")
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_PROXIMITY -> {
                // AOSP's own test: binary sensors report 0 or their maximum,
                // ranged ones report centimetres.
                val distance = event.values[0]
                onProximity(distance >= 0f && distance < min(event.sensor.maximumRange, NEAR_CM))
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val z = event.values[2]
                gravityZ = if (gravityZ.isNaN()) z else gravityZ + (z - gravityZ) * GRAVITY_SMOOTHING
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun onProximity(isNear: Boolean) {
        if (isNear == near) return
        near = isNear
        Log.d(TAG, if (isNear) "near" else "far")
        if (isNear) {
            handler.removeCallbacks(lowered)
            // A blip away and back while talking: the dictation carries on.
            if (ownsDictation) return
            if (!sawFar || dictation.isActive) return
            gravityZ = Float.NaN
            accelerometer?.let { sensors?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
            nearSince = SystemClock.elapsedRealtime()
            handler.postDelayed(raiseCheck, RAISE_HOLD_MS)
        } else {
            sawFar = true
            handler.removeCallbacks(raiseCheck)
            stopReadingTilt()
            if (ownsDictation) handler.postDelayed(lowered, LOWER_HOLD_MS)
        }
    }

    /**
     * Near has held long enough. The phone may still be swinging up into
     * place, so an unsure tilt is checked again for a moment before giving up.
     */
    private val raiseCheck: Runnable = object : Runnable {
        override fun run() {
            if (!armed || near != true || dictation.isActive) return
            val z = gravityZ
            if (z.isNaN() || abs(z) > UPRIGHT_MAX_Z) {
                if (SystemClock.elapsedRealtime() - nearSince < RAISE_GIVE_UP_MS) {
                    handler.postDelayed(this, RAISE_RECHECK_MS)
                } else {
                    Log.d(TAG, "near but not upright (z=$z), ignored")
                    stopReadingTilt()
                }
                return
            }
            stopReadingTilt()
            Log.d(TAG, "raised (z=$z), starting")
            if (!dictation.micPressed()) return
            // No key, no permission: the bar says so, and that wants a screen.
            if (!dictation.isRecording) return
            ownsDictation = true
            holdScreenOff()
            buzz()
        }
    }

    private val lowered = Runnable {
        if (!ownsDictation) return@Runnable
        Log.d(TAG, "lowered, stopping")
        ownsDictation = false
        releaseScreen()
        dictation.stopRecording()
    }

    private fun stopReadingTilt() {
        accelerometer?.let { sensors?.unregisterListener(this, it) }
    }

    private fun holdScreenOff() {
        val pm = power ?: return
        if (!pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) return
        screenOff = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, WAKE_LOCK_TAG).apply {
            setReferenceCounted(false)
            acquire(SCREEN_OFF_MAX_MS)
        }
    }

    private fun releaseScreen() {
        val lock = screenOff ?: return
        screenOff = null
        // Still at the ear (the dictation ended some other way): wait for the
        // face to move away, as a call does, instead of lighting up a cheek.
        if (lock.isHeld) lock.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY)
    }

    /**
     * The only sign it is listening, with the screen dark against a face. It
     * also tells you a near-miss was a miss: no buzz, no recording.
     */
    private fun buzz() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        } ?: return
        vibrator.vibrate(VibrationEffect.createOneShot(BUZZ_MS, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private companion object {
        const val TAG = "RaiseToTalk"
        const val WAKE_LOCK_TAG = "mutterboard:raise-to-talk"
        const val NEAR_CM = 5f
        const val RAISE_HOLD_MS = 300L
        const val RAISE_RECHECK_MS = 100L
        const val RAISE_GIVE_UP_MS = 1_200L
        // Long enough to ride out the sensor flickering as the phone shifts
        // against an ear; it is also the delay before transcribing starts.
        const val LOWER_HOLD_MS = 300L

        // Gravity along the screen's normal, in m/s². Upright is 0, flat on a
        // table is 9.8. 5 means tilted more than about 60 degrees from flat:
        // an ear, not a hand held over a phone being typed on.
        const val UPRIGHT_MAX_Z = 5f
        const val GRAVITY_SMOOTHING = 0.3f
        const val BUZZ_MS = 60L

        // A backstop, never the way a dictation is meant to end.
        const val SCREEN_OFF_MAX_MS = 10 * 60 * 1000L
    }
}
