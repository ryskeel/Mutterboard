package it.palsoftware.pastiera.mutterboard

import org.junit.Assert.assertEquals
import org.junit.Test

class FailingKeyTestTest {

    @Test
    fun cleanLineDropsNothing() {
        assertEquals(emptyMap<Char, Int>(), FailingKeyTest.drops("the quick brown fox", "the quick brown fox"))
    }

    @Test
    fun aMissingLetterIsADrop() {
        assertEquals(mapOf('t' to 2), FailingKeyTest.drops("the quick brown fox jumps over the lazy dog", "he quick brown fox jumps over he lazy dog"))
    }

    @Test
    fun aSlipOntoAnotherKeyIsNotADrop() {
        // "quick" typed "qyick": u replaced by y, which is a slip, not a dead key.
        assertEquals(emptyMap<Char, Int>(), FailingKeyTest.drops("quick", "qyick"))
    }

    @Test
    fun extraLettersAndCaseAndSpacesDoNotCount() {
        assertEquals(emptyMap<Char, Int>(), FailingKeyTest.drops("pack my box", "Packk mybox"))
    }

    @Test
    fun aKeyThatKeepsFailingIsFound() {
        val rounds = FailingKeyTest.LINES.map { it to it.replaceFirst("a", "").replaceFirst("t", "") }
        val counts = FailingKeyTest.count(rounds)
        val failing = FailingKeyTest.failing(counts)
        assert('a' in failing) { counts.toString() }
        assert('t' in failing) { counts.toString() }
    }

    @Test
    fun oneStrayDropBlamesNoKey() {
        val rounds = FailingKeyTest.LINES.mapIndexed { i, line -> line to if (i == 0) line.replaceFirst("q", "") else line }
        assertEquals("", FailingKeyTest.failing(FailingKeyTest.count(rounds)))
    }

    @Test
    fun everyLetterIsAskedAtLeastFiveTimes() {
        val counts = FailingKeyTest.count(FailingKeyTest.LINES.map { it to it })
        assertEquals(26, counts.size)
        assert(counts.all { it.asked >= 5 }) { counts.filter { it.asked < 5 }.toString() }
    }
}
