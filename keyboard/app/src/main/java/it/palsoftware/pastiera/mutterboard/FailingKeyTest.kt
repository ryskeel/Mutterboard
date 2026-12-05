package it.palsoftware.pastiera.mutterboard

/**
 * The key test behind Settings > Auto-correction > Failing keys: the user types
 * pangrams without fixing anything, and a key that fails shows up as its letter
 * missing from what arrived.
 *
 * Only clean drops count. A typed line is aligned to its target letter by
 * letter (longest common subsequence, spaces and case ignored), and a target
 * letter left unmatched counts as missed only when nothing extra was typed in
 * the same gap. A gap with extra letters in it is a slip onto another key,
 * which is ordinary typing and says nothing about the key; a failing key
 * produces nothing at all, so that is the one thing counted.
 */
object FailingKeyTest {

    // Five pangrams, so every letter is asked for at least five times and a
    // rare letter can show two misses.
    val LINES = listOf(
        "the quick brown fox jumps over the lazy dog",
        "pack my box with five dozen liquor jugs",
        "how vexingly quick daft zebras jump",
        "sphinx of black quartz judge my vow",
        "the five boxing wizards jump quickly",
    )

    data class LetterCount(val letter: Char, val asked: Int, val missed: Int)

    /** Per letter of [target], how many were dropped from [typed]. */
    fun drops(target: String, typed: String): Map<Char, Int> {
        val t = letters(target)
        val u = letters(typed)
        // lcs[i][j] = LCS length of t[i..] and u[j..].
        val lcs = Array(t.length + 1) { IntArray(u.length + 1) }
        for (i in t.length - 1 downTo 0) for (j in u.length - 1 downTo 0) {
            lcs[i][j] = if (t[i] == u[j]) lcs[i + 1][j + 1] + 1 else maxOf(lcs[i + 1][j], lcs[i][j + 1])
        }
        val dropped = HashMap<Char, Int>()
        val gapTarget = ArrayList<Char>()
        var gapHasExtra = false
        fun closeGap() {
            if (!gapHasExtra) gapTarget.forEach { dropped.merge(it, 1, Int::plus) }
            gapTarget.clear()
            gapHasExtra = false
        }
        var i = 0
        var j = 0
        while (i < t.length || j < u.length) {
            when {
                i < t.length && j < u.length && t[i] == u[j] && lcs[i][j] == lcs[i + 1][j + 1] + 1 -> {
                    closeGap(); i++; j++
                }
                j < u.length && (i == t.length || lcs[i][j + 1] >= lcs[i + 1][j]) -> {
                    gapHasExtra = true; j++
                }
                else -> {
                    gapTarget.add(t[i]); i++
                }
            }
        }
        closeGap()
        return dropped
    }

    /** Asked and missed per letter across every line typed so far. */
    fun count(rounds: List<Pair<String, String>>): List<LetterCount> {
        val asked = HashMap<Char, Int>()
        val missed = HashMap<Char, Int>()
        for ((target, typed) in rounds) {
            letters(target).forEach { asked.merge(it, 1, Int::plus) }
            drops(target, typed).forEach { (c, n) -> missed.merge(c, n, Int::plus) }
        }
        return asked.keys.sorted().map { LetterCount(it, asked.getValue(it), missed[it] ?: 0) }
    }

    /**
     * Letters that dropped often enough to blame the key: twice at least, and
     * one time in ten. A working key almost never loses a letter cleanly, so
     * two drops of the same one in five short lines is already unusual; the
     * rate keeps a letter typed fifteen times from being blamed for two.
     */
    fun failing(counts: List<LetterCount>): String =
        counts.filter { it.missed >= 2 && it.missed * 10 >= it.asked }
            .joinToString("") { it.letter.toString() }

    private fun letters(s: String) = s.lowercase().filter { it in 'a'..'z' }
}
