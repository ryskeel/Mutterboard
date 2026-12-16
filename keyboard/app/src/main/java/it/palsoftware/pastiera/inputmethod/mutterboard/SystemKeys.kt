package it.palsoftware.pastiera.inputmethod.mutterboard

import android.view.KeyEvent

/**
 * Mutterboard: keys that must never bring the bar back.
 *
 * A key pressed while a field is connected and the bar is hidden reads as "I am
 * about to type", so the keyboard puts the bar up. YouTube keeps its hidden
 * search field connected through fullscreen, so pressing volume over a video
 * popped up an empty bar, at its portrait size when the phone was sideways.
 * Seen in the log on Android 17: a volume-down at 08:38:30.857, the bar shown at
 * 08:38:31.017, no request from YouTube in between. None of these keys type, so
 * none of them are a reason to show a keyboard.
 */
object SystemKeys {
    private val NEVER_WAKE = setOf(
        KeyEvent.KEYCODE_VOLUME_UP,
        KeyEvent.KEYCODE_VOLUME_DOWN,
        KeyEvent.KEYCODE_VOLUME_MUTE,
        KeyEvent.KEYCODE_MUTE,
        KeyEvent.KEYCODE_HEADSETHOOK,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY,
        KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_MEDIA_STOP,
        KeyEvent.KEYCODE_MEDIA_NEXT,
        KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
        KeyEvent.KEYCODE_MEDIA_REWIND,
        KeyEvent.KEYCODE_CAMERA,
        KeyEvent.KEYCODE_FOCUS,
        KeyEvent.KEYCODE_POWER,
        KeyEvent.KEYCODE_SLEEP,
        KeyEvent.KEYCODE_WAKEUP,
        KeyEvent.KEYCODE_BRIGHTNESS_UP,
        KeyEvent.KEYCODE_BRIGHTNESS_DOWN,
    )

    fun wakesBar(keyCode: Int): Boolean = keyCode !in NEVER_WAKE
}
