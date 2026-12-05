package it.palsoftware.pastiera.inputmethod.mutterboard

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.KeyEvent

/**
 * Mutterboard fixes for the home screen.
 *
 * 1. Launchers that keep a search box focused on the home screen (Niagara's
 *    "Search apps", so a hardware keyboard can type-to-search) made the auto-show
 *    setting put the full bar up every time you went home. Pastierina mode only
 *    hid it by being small. The home screen never auto-shows. Typing on the keys
 *    still reaches the search box, and the bar comes up with the first keypress
 *    like anywhere else.
 *
 * 2. When the launcher's connection has gone stale, plain keys go to it as raw
 *    key events, the way Gboard and the stock keyboard hand them over, instead of
 *    being typed through the InputConnection. Niagara's first letter swaps its
 *    hidden home field for the visible search field, which bumps the connection's
 *    session; the IME is told through a restart that races its own startInput
 *    for the new field. When the restart loses, every later commitText carries
 *    the old session and Niagara drops it ("Session id mismatch
 *    header.sessionId: 0 currentSessionId: 1" in its log), so typing froze after
 *    one letter. A raw key never touches the connection, so the race cannot
 *    reach it.
 *
 *    Only a stale connection goes raw, because raw keys get no autocorrect and
 *    Ry searches the web from that box. A stale session answers
 *    getTextBeforeCursor with null where a live field answers "" at least, so
 *    the service asks before each plain key and stays raw until the next
 *    startInput, which is the late restart arriving. Sending every home-screen
 *    key raw fixed the freeze too (tested two dozen times) and was dropped for
 *    costing the corrections. Alt, Ctrl, Sym and Fn always go through the
 *    keyboard, because those layers and shortcuts are its own.
 */
object HomeScreen {
    fun isHomeApp(context: Context, packageName: String?): Boolean {
        if (packageName == null) return false
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == packageName
    }

    private const val KEYBOARD_LAYER_META =
        KeyEvent.META_ALT_ON or KeyEvent.META_CTRL_ON or KeyEvent.META_SYM_ON or
            KeyEvent.META_FUNCTION_ON or KeyEvent.META_META_ON

    /** Keys the launcher can take raw. Shift is allowed: the raw event carries it. */
    fun isPassThroughKey(keyCode: Int, event: KeyEvent?): Boolean {
        if (event == null || (event.metaState and KEYBOARD_LAYER_META) != 0) return false
        return keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z ||
            keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 ||
            keyCode == KeyEvent.KEYCODE_SPACE ||
            keyCode == KeyEvent.KEYCODE_DEL ||
            keyCode == KeyEvent.KEYCODE_ENTER
    }
}
