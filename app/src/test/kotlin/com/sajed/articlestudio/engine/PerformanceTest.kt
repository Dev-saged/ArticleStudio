package com.sajed.articlestudio.engine

import com.sajed.articlestudio.data.ArticleRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceTest {
    private fun row(id: Long, labels: String) = ArticleRow(id, 1, id.toInt(), "t$id", labels, "exported", 900, "p", "", 0, 0, "s", "https://x/$id")

    @Test fun articleScoreUsesOnlyAvailableSignals() {
        assertNull(PerformanceRules.articleScore(null, 0, null, 0.0))
        assertEquals(0.8, PerformanceRules.articleScore(4, 0, null, 0.0)!!, 1e-9)
        assertEquals((0.8 + 0.6 + 0.5) / 3, PerformanceRules.articleScore(4, 60, 5.0, 10.0)!!, 1e-9)
    }

    @Test fun rankNeedsTwoArticlesPerLabelAndFlagsClearlyWeak() {
        val rows = listOf(row(1, "أخبار،هواتف"), row(2, "هواتف"), row(3, "ألعاب"), row(4, "ألعاب"), row(5, "منوعات"), row(6, "منوعات"), row(7, "نادر"))
        val scores = mapOf(1L to .9, 2L to .8, 3L to .3, 4L to .2, 5L to .6, 6L to .6, 7L to 1.0)
        val (top, weak) = PerformanceRules.rank(scores, rows)
        assertEquals("هواتف", top.first().label)
        assertTrue(top.none { it.label == "نادر" })
        assertEquals(listOf("ألعاب"), weak.map { it.label })
    }

    @Test fun hintsPromptKeepsExplorationShare() {
        val h = PlanHints(listOf(LabelScore("هواتف", .9, 3)), listOf(LabelScore("ألعاب", .2, 2)), 30)
        val p = h.prompt(10)
        assertTrue(p.contains("نحو 7") && p.contains("هواتف") && p.contains("ألعاب") && p.contains("استكشاف"))
        assertEquals("", PlanHints(emptyList(), emptyList(), 30).prompt(10))
    }
}
