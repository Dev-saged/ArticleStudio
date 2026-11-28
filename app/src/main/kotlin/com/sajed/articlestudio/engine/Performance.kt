package com.sajed.articlestudio.engine

import android.content.Context
import com.sajed.articlestudio.data.ArticleDao
import com.sajed.articlestudio.data.ArticleRow
import com.sajed.articlestudio.data.MetricEntity
import com.sajed.articlestudio.data.ReviewDao
import com.sajed.articlestudio.data.SocialDao
import com.sajed.articlestudio.social.Metrics
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** أداء وسم: متوسط درجات مقالاته (0..1) وعددها. */
data class LabelScore(val label: String, val score: Double, val n: Int)

/** إرشاد التخطيط: مواضيع تنجح، ومواضيع تُتجنب، ونسبة الاستكشاف الحر. */
data class PlanHints(val top: List<LabelScore>, val weak: List<LabelScore>, val explore: Int) {
    val empty get() = top.isEmpty() && weak.isEmpty()
    fun prompt(n: Int): String {
        if (empty) return ""
        val guided = Math.round(n * (100 - explore) / 100.0).toInt()
        return buildString {
            append("\nإرشاد من أداء المقالات السابقة (تقييم صاحب المدونة والتفاعل والجودة): ")
            if (top.isNotEmpty()) append("اجعل نحو $guided من المواضيع في هذه الأقسام الأنجح: ${top.joinToString("، ") { it.label }}. ")
            if (weak.isNotEmpty()) append("قلّل من: ${weak.joinToString("، ") { it.label }}. ")
            append("والباقي استكشاف حر لأقسام وزوايا جديدة.")
        }
    }
}

/** قواعد الحلقة (خالصة وقابلة للاختبار). */
object PerformanceRules {
    /** درجة المقال من المتاح فقط: النجوم/5، الجودة/100، التفاعل/أعلى تفاعل. */
    fun articleScore(stars: Int?, quality: Int, engagement: Double?, maxEngagement: Double): Double? {
        val parts = buildList {
            if (stars != null && stars > 0) add(stars / 5.0)
            if (quality > 0) add(quality / 100.0)
            if (engagement != null && maxEngagement > 0) add((engagement / maxEngagement).coerceIn(0.0, 1.0))
        }
        return if (parts.isEmpty()) null else parts.average()
    }

    fun labelsOf(raw: String) = raw.split(',', '،', '|').map { it.trim() }.filter { it.length in 2..30 }

    /** الأقوى والأضعف من وسوم لها مقالان على الأقل؛ الضعيف يُذكر فقط إن قلّ بوضوح (0.15) عن المتوسط. */
    fun rank(scores: Map<Long, Double>, rows: List<ArticleRow>): Pair<List<LabelScore>, List<LabelScore>> {
        val by = HashMap<String, MutableList<Double>>()
        rows.forEach { r -> scores[r.id]?.let { s -> labelsOf(r.labels).forEach { by.getOrPut(it) { ArrayList() } += s } } }
        val all = by.filterValues { it.size >= 2 }.map { (k, v) -> LabelScore(k, v.average(), v.size) }.sortedByDescending { it.score }
        if (all.size < 2) return all.take(3) to emptyList()
        val mean = all.map { it.score }.average()
        return all.take(4).filter { it.score >= mean } to all.takeLast(3).filter { it.score <= mean - 0.15 }
    }
}

@Singleton
class Performance @Inject constructor(@ApplicationContext ctx: Context, private val arts: ArticleDao, private val reviews: ReviewDao, private val social: SocialDao) {
    private val prefs = ctx.getSharedPreferences("perf", Context.MODE_PRIVATE)
    private val _explore = MutableStateFlow(prefs.getInt("explore", 30))
    /** نسبة الاستكشاف الحر (٪) لمنع تضيّق المواضيع. */
    val explore: StateFlow<Int> = _explore.asStateFlow()
    fun setExplore(v: Int) { val x = v.coerceIn(10, 90); prefs.edit().putInt("explore", x).apply(); _explore.value = x }

    /** درجة كل مقال له بيانات (للترتيب وإعادة النشر). */
    suspend fun articleScores(): Map<Long, Double> {
        val rows = arts.observeRows().first()
        val stars = reviews.all().associate { it.articleId to it.rating }
        val eng = social.metrics().groupBy(MetricEntity::articleId).mapValues { (_, v) -> v.sumOf(Metrics::weight) }
        val max = eng.values.maxOrNull() ?: 0.0
        return rows.mapNotNull { r -> PerformanceRules.articleScore(stars[r.id], r.quality, eng[r.id], max)?.let { r.id to it } }.toMap()
    }

    suspend fun hints(siteId: String): PlanHints {
        val rows = arts.observeRows().first().filter { it.siteId == siteId }
        val (top, weak) = PerformanceRules.rank(articleScores(), rows)
        return PlanHints(top, weak, _explore.value)
    }
}
