package com.sajed.articlestudio.social

import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random

/**
 * الجدولة الموزونة: تختار موعداً لمنشور غير عاجل (قديم أو معاد) داخل نافذة ساعات الحساب،
 * مفضّلةً ساعات النشاط المعروفة لكل منصة، أو ما تعلّمته من تفاعل مقاس، مع فاصل يمنع التكدس.
 * المقالات الجديدة لا تمر بها: تُشارك فور نشرها.
 */
object Scheduler {
    /** ساعات النشاط الابتدائية لكل منصة (قيمة بدء لا ادعاء تعلّم). */
    val DEFAULT_HOURS = mapOf(
        "instagram" to listOf(19, 20, 21), "x" to listOf(12, 13, 20, 21, 22), "linkedin" to listOf(8, 9, 17, 18),
        "facebook" to listOf(13, 14, 15, 19, 20), "threads" to listOf(19, 20, 21), "telegram" to listOf(9, 10, 20, 21), "bluesky" to listOf(18, 19, 20, 21),
    )
    const val MIN_SAMPLES = 8

    /** أفضل الساعات: من التفاعل المقاس إن كفى (8 قياسات فأكثر)، وإلا القيم الابتدائية. */
    fun hours(platform: String, learned: Map<Int, Double>, samples: Int): List<Int> =
        if (samples >= MIN_SAMPLES && learned.isNotEmpty()) learned.entries.sortedByDescending { it.value }.take(4).map { it.key }.sorted()
        else DEFAULT_HOURS[platform] ?: listOf(10, 20)

    /** جملة تشرح القرار للمستخدم. */
    fun explain(platform: String, learned: Map<Int, Double>, samples: Int, name: String): String {
        val h = hours(platform, learned, samples)
        val span = "${h.first()}–${h.last() + 1}"
        return if (samples >= MIN_SAMPLES) "أنشر القديم والمعاد بين $span لأنه أنشط وقت لجمهورك على $name ($samples منشوراً قِيس تفاعله)"
        else "لا قياسات كافية بعد على $name: أوزّع القديم والمعاد على ساعات النشاط المعروفة ($span) داخل نافذتك"
    }

    /**
     * أقرب موعد ≥ from: ساعة مفضّلة داخل نافذة الحساب، لا يقل بعده عن أي موعد محجوز بأقل من gapMin.
     * إن لم تتقاطع المفضّلة مع النافذة تُستعمل كل ساعات النافذة. يبحث حتى 7 أيام.
     */
    fun slot(from: Long, preferred: List<Int>, winFrom: Int, winTo: Int, gapMin: Int, taken: List<Long>, zone: ZoneId, r: Random = Random): Long {
        val gap = gapMin.coerceAtLeast(5) * 60_000L
        val inWin = (0..23).filter { ShareRules.inWindow(winFrom, winTo, it) }
        val good = preferred.filter { it in inWin }.ifEmpty { inWin }.ifEmpty { (0..23).toList() }
        val start = Instant.ofEpochMilli(from).atZone(zone).withMinute(0).withSecond(0).withNano(0)
        for (h in 0 until 24 * 7) {
            val t = start.plusHours(h.toLong())
            if (t.hour !in good) continue
            for (m in listOf(0, 15, 30, 45)) {
                val c = t.plusMinutes(m.toLong()).toInstant().toEpochMilli() + r.nextLong(0, 4 * 60_000L)
                if (c < from) continue
                if (taken.none { kotlin.math.abs(it - c) < gap }) return c
            }
        }
        return from + gap
    }
}
