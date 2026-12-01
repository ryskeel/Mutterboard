package it.palsoftware.pastiera.core.suggestions

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

/**
 * Ry's own typing as the scorecard: the corrections CorrectionAudit logged on
 * the phone, replayed through the typo model with the word before each one.
 * The log is his messages, so it never enters the repo; pull it and point at it:
 *
 *   adb exec-out run-as com.example.mutterboard cat files/autocorrect-audit.tsv > /some/where.tsv
 *   OWN_TYPING_AUDIT=/some/where.tsv ./gradlew :keyboard:testDebugUnitTest --tests '*OwnTypingScorecardTest*'
 *
 * Report: build/own-typing-scorecard.txt. What each logged correction becomes:
 *  - undone, then he typed another word: that word is the answer ("bsed",
 *    undone from bed, then "based"). Only words a slip or two from what he typed.
 *  - undone, then he kept his word: it should be left alone ("stronk").
 *  - undone, then he typed the fix back by hand: the fix was right.
 *  - not undone: the fix stands. A proxy, since a wrong fix he never noticed
 *    is in here too; the point is that a change should not lose many of them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class OwnTypingScorecardTest {

    private data class Case(val previous: String?, val typed: String, val answer: String, val kind: String)

    @Test
    fun scorecard() {
        val path = System.getenv("OWN_TYPING_AUDIT") ?: return
        val repository = EnglishFixture.repository(RuntimeEnvironment.getApplication())
        val bigrams = EnglishFixture.bigrams()
        val known = EnglishFixture.knownWords()
        val cases = readCases(File(path), repository)

        val report = StringBuilder("${cases.size} cases: " +
            cases.groupingBy { it.kind }.eachCount().entries.joinToString { "${it.key} ${it.value}" } + "\n")
        report.append("right / wrong word / left alone, per kind (for \"leave alone\", right means left alone)\n")
        val baseline = mutableMapOf<Case, String?>()
        for ((label, tuning) in tunings) {
            val model = TypoModel(repository, Locale.ENGLISH, tuning, { known }) { bigrams }.also { it.buildSoundAlikes() }
            val outs = cases.associateWith { c -> model.correct(c.typed, c.previous)?.word }
            report.append("%-24s".format(label))
            for (kind in KINDS) {
                val subset = cases.filter { it.kind == kind }
                var right = 0; var wrong = 0; var left = 0
                for (c in subset) {
                    val out = outs[c]
                    when {
                        out == null && kind == LEAVE -> right++
                        out == null -> left++
                        out.equals(c.answer, ignoreCase = true) -> right++
                        else -> wrong++
                    }
                }
                report.append(" | %s %d/%d/%d".format(kind, right, wrong, left))
            }
            report.append("\n")
            if (baseline.isEmpty()) {
                baseline.putAll(outs)
            } else {
                val gained = cases.filter { okay(it, outs[it]) && !okay(it, baseline[it]) }
                val lost = cases.filter { !okay(it, outs[it]) && okay(it, baseline[it]) }
                report.append("    gained ${gained.size}: ${gained.take(40).joinToString(" ") { show(it, outs[it]) }}\n")
                report.append("    lost ${lost.size}: ${lost.take(40).joinToString(" ") { show(it, outs[it]) }}\n")
            }
        }
        File("build/own-typing-scorecard.txt").writeText(report.toString())
        println(report)
    }

    private fun okay(c: Case, out: String?) =
        if (c.kind == LEAVE) out == null else out.equals(c.answer, ignoreCase = true)

    private fun show(c: Case, out: String?) = "${c.typed}>${out ?: "-"}(${c.answer})"

    // The first tuning is the baseline the others are diffed against.
    private val tunings: List<Pair<String, TypoModel.Tuning>> = listOf(
        "shipped" to TypoModel.Tuning(),
        "before worn keys" to TypoModel.Tuning(wornKeys = "", leaveStretched = false),
    )

    private fun readCases(file: File, repository: DictionaryRepository): List<Case> {
        val rows = file.readLines().map { it.split('\t') }.filter { it.size >= 7 }
        val cases = mutableListOf<Case>()
        var i = 0
        while (i < rows.size) {
            val r = rows[i]
            if (r[1] != "corrected" || r[2] !in TYPO_SOURCES) { i++; continue }
            val previous = r[3].ifBlank { null }
            val typed = r[4]
            val fixed = r[5]
            val undo = rows.getOrNull(i + 1)?.takeIf { it[1] == "undone" && it[4] == typed && it[5] == fixed }
            if (undo == null) {
                cases += Case(previous, typed, fixed, ACCEPTED)
                i++; continue
            }
            val after = rows.getOrNull(i + 2)?.takeIf { it[1] == "after-undo" && it[4] == typed }
            i += if (after != null) 3 else 2
            after ?: continue
            val word = after[5]
            val key = after[6]
            when {
                // Backspaced to type punctuation, not to reject the fix.
                key !in listOf("space", "enter", "") -> Unit
                word.equals(fixed, ignoreCase = true) -> cases += Case(previous, typed, fixed, REDID)
                word == typed -> cases += Case(previous, typed, typed, LEAVE)
                distance(typed.lowercase(), word.lowercase()) <= 2 && repository.isKnownWord(word) ->
                    cases += Case(previous, typed, word, WANTED)
            }
        }
        return cases
    }

    private fun distance(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var diagonal = d[0]
            d[0] = i
            for (j in 1..b.length) {
                val above = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, diagonal + if (a[i - 1] == b[j - 1]) 0 else 1)
                diagonal = above
            }
        }
        return d[b.length]
    }

    private companion object {
        const val WANTED = "wanted other"
        const val LEAVE = "leave alone"
        const val REDID = "fix was right"
        const val ACCEPTED = "accepted"
        val KINDS = listOf(WANTED, LEAVE, REDID, ACCEPTED)
        val TYPO_SOURCES = setOf("typo", "typo-late")
    }
}
