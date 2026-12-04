package it.palsoftware.pastiera.core.suggestions

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * How [LoneIFixer] does on held-out sentences. Every "I" is typed "i" and must
 * stay "I"; every "it" loses its T and must come back. The two are not equally
 * common on the phone: Ry types "i" for "I" far more often than he loses the T
 * of "it", so a wrong "it" costs more than a missed one, and the report weighs
 * them by his log (19 "it" for 543 "I" among lone i's he typed).
 *
 *   ./gradlew :keyboard:testDebugUnitTest --tests '*LoneIScorecardTest*'
 *
 * Report: keyboard/app/build/lone-i-scorecard.txt
 */
class LoneIScorecardTest {

    private data class Case(val before: String?, val written: String, val after: String)

    @Test
    fun scorecard() {
        val table = EnglishFixture.bigrams()
        val cases = EnglishFixture.heldOutSentences().flatMap { sentence ->
            val tokens = EnglishFixture.tokens(sentence)
            tokens.indices.mapNotNull { i ->
                val word = tokens[i]
                if (word != "I" && !word.equals("it", ignoreCase = true)) return@mapNotNull null
                val after = tokens.getOrNull(i + 1) ?: return@mapNotNull null
                Case(tokens.getOrNull(i - 1), if (word == "I") "I" else "it", after)
            }
        }
        val iCases = cases.filter { it.written == "I" }
        val itCases = cases.filter { it.written == "it" }
        val report = StringBuilder("${iCases.size} I, ${itCases.size} it, each followed by a word\n")
        report.append("threshold | I made it | it brought back | per 1000 of Ry's lone i's: wrong, fixed\n")
        var shipped: Pair<Double, Double>? = null
        for (threshold in listOf(1.0, 3.0, 10.0, 30.0, 100.0, 300.0)) {
            val wrong = iCases.count { LoneIFixer.prefersIt(table, it.before, it.after, threshold) }
            val fixed = itCases.count { LoneIFixer.prefersIt(table, it.before, it.after, threshold) }
            val wrongRate = wrong.toDouble() / iCases.size
            val fixedRate = fixed.toDouble() / itCases.size
            val perThousandWrong = 1000 * wrongRate * I_SHARE
            val perThousandFixed = 1000 * fixedRate * (1 - I_SHARE)
            report.append("%9.0f | %4.1f%% | %5.1f%% | %5.1f, %5.1f\n".format(
                threshold, 100 * wrongRate, 100 * fixedRate, perThousandWrong, perThousandFixed))
            if (threshold == LoneIFixer.DEFAULT_THRESHOLD) shipped = perThousandWrong to perThousandFixed
        }
        val examples = iCases.filter { LoneIFixer.prefersIt(table, it.before, it.after) }
        report.append("I made it at the shipped threshold: " +
            examples.take(40).joinToString(" | ") { "${it.before ?: "^"} I ${it.after}" } + "\n")
        File("build/lone-i-scorecard.txt").writeText(report.toString())
        println(report)
        val (wrong, fixed) = shipped!!
        assertTrue("the shipped threshold must fix more than it breaks: $report", fixed > wrong)
    }

    private companion object {
        const val I_SHARE = 543.0 / 562.0
    }
}
