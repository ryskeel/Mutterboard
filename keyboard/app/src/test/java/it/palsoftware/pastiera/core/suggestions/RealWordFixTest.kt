package it.palsoftware.pastiera.core.suggestions

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RealWordFixTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val repository by lazy { EnglishFixture.repository(context) }
    private val bigrams by lazy { EnglishFixture.bigrams() }

    private fun controller(tuning: TypoModel.Tuning = TypoModel.Tuning()): AutoReplaceController {
        val typo = TypoModel(repository, Locale.ENGLISH, tuning) { bigrams }
        return AutoReplaceController(
            repository = repository,
            suggestionEngine = SuggestionEngine(repository, Locale.ENGLISH),
            settingsProvider = { SuggestionSettings(autoReplaceOnSpaceEnter = true) },
            typoModel = typo,
            bigrams = { bigrams },
            exactReplacementProvider = { word, _ -> if (word == "i") "I" else null },
            realWordFixer = RealWordFixer(repository, Locale.ENGLISH, { bigrams }, TypoModel(repository, Locale.ENGLISH, RealWordFixer.SLIP_TUNING) { bigrams })
        )
    }

    private fun space(controller: AutoReplaceController, text: String, word: String): FakeInputConnection {
        val connection = FakeInputConnection(context, text)
        val tracker = CurrentWordTracker(onWordChanged = {}, onWordReset = {})
        tracker.setWord(word)
        controller.handleBoundary(KeyEvent.KEYCODE_SPACE, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE), tracker, connection)
        return connection
    }

    @Test
    fun slipIsFixedOnceTheNextWordIsTypedAndBackspaceUndoesIt() {
        val controller = controller()
        val connection = space(controller, "we where going", "going")
        assertEquals("we were going ", connection.text)
        assertTrue(controller.handleBackspaceUndo(KeyEvent.KEYCODE_DEL, connection))
        assertEquals("we where going ", connection.text)
    }

    @Test
    fun typoCorrectionIsJudgedAgainByTheNextWord() {
        // Without worn keys: with a dropped T cheap, the space bar already
        // picks "left" and there is nothing for the next word to settle.
        val controller = controller(TypoModel.Tuning(wornKeys = ""))
        val connection = FakeInputConnection(context, "they lef")
        val tracker = CurrentWordTracker(onWordChanged = {}, onWordReset = {})
        fun type(word: String) {
            tracker.setWord(word)
            controller.handleBoundary(KeyEvent.KEYCODE_SPACE, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE), tracker, connection)
        }
        type("lef")
        assertEquals("they let ", connection.text)
        connection.commitText("a", 1)
        type("a")
        assertEquals("they left a ", connection.text)
        // Backspace puts back the space bar's choice, the step being undone.
        assertTrue(controller.handleBackspaceUndo(KeyEvent.KEYCODE_DEL, connection))
        assertEquals("they let a ", connection.text)
    }

    /** Types [words] one at a time into [start], pressing space after each. */
    private fun typeWords(controller: AutoReplaceController, start: String, vararg words: String): FakeInputConnection {
        val connection = FakeInputConnection(context, start)
        val tracker = CurrentWordTracker(onWordChanged = {}, onWordReset = {})
        for (word in words) {
            connection.commitText(word, 1)
            tracker.setWord(word)
            controller.handleBoundary(KeyEvent.KEYCODE_SPACE, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE), tracker, connection)
        }
        return connection
    }

    @Test
    fun droppedWornKeysAreFixed() {
        // Ry's first day on worn keys: a lost P and A, and a word the
        // dictionary did not have.
        assertEquals("the new update ", typeWords(controller(), "the new ", "udate").text)
        assertEquals("the new update ", typeWords(controller(), "the new ", "updte").text)
        assertEquals("the autocorrect ", typeWords(controller(), "the ", "autocrrect").text)
    }

    @Test
    fun loneIBecomesItWhenTheNextWordSaysSo() {
        val controller = controller()
        val connection = typeWords(controller, "but ", "i", "is")
        assertEquals("but it is ", connection.text)
        assertTrue(controller.handleBackspaceUndo(KeyEvent.KEYCODE_DEL, connection))
        assertEquals("but I is ", connection.text)
    }

    @Test
    fun loneIAtSentenceStartBecomesCapitalIt() {
        assertEquals("Fine. It is ", typeWords(controller(), "Fine. ", "i", "is").text)
    }

    @Test
    fun loneIStaysIWhenItFits() {
        assertEquals("but I think ", typeWords(controller(), "but ", "i", "think").text)
        assertEquals("and I was ", typeWords(controller(), "and ", "i", "was").text)
    }

    @Test
    fun anIThatWasTypedIsNeverReconsidered() {
        assertEquals("but I is ", typeWords(controller(), "but ", "I", "is").text)
    }

    @Test
    fun slippedContractionEndingIsFixed() {
        val controller = controller()
        assertEquals("quick or there's gonna ", space(controller, "quick or there'd gonna", "gonna").text)
    }

    @Test
    fun correctTextIsLeftAlone() {
        val controller = controller()
        for (sentence in listOf("I want to go", "the show must go", "we are in the", "I feel ill today", "I said there'd be cake", "she'd like that", "we'll see you")) {
            val words = sentence.split(' ')
            assertEquals(sentence + " ", space(controller, sentence, words.last()).text)
        }
    }

    private class FakeInputConnection(context: Context, initialText: String) :
        BaseInputConnection(View(context), true) {
        private val buffer = StringBuilder(initialText)
        val text: String get() = buffer.toString()
        override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence = buffer.takeLast(n)
        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
            buffer.delete((buffer.length - beforeLength).coerceAtLeast(0), buffer.length)
            return true
        }
        override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
            buffer.append(text ?: "")
            return true
        }
        override fun beginBatchEdit(): Boolean = true
        override fun endBatchEdit(): Boolean = true
    }
}
