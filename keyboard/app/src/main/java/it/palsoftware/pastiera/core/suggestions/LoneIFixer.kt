package it.palsoftware.pastiera.core.suggestions

/**
 * Mutterboard: a lone "i" is "I" to the space bar, but on a keyboard whose T
 * fails it is often "it" ("i is fine"). Once the next word is typed the
 * word-pair table can tell: "i is" and "but i was" read very differently.
 *
 * The bar is Ry's own odds. Of 562 times the keyboard made "i" into "I", he
 * undid 19 to type "it" and no other word more than twice, so "it" has to
 * fit the words either side [threshold] times better than "I" before the
 * keyboard changes its mind. Measured in LoneIScorecardTest.
 */
object LoneIFixer {

    const val DEFAULT_THRESHOLD = 30.0

    fun prefersIt(table: BigramModel, previous: String?, next: String, threshold: Double = DEFAULT_THRESHOLD): Boolean {
        fun fit(word: String) = table.likelihood(previous, word) * table.likelihood(word, next)
        return fit("it") > threshold * fit("I")
    }
}
