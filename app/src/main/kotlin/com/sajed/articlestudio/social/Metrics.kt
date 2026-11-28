package com.sajed.articlestudio.social

import com.sajed.articlestudio.data.MetricEntity
import com.sajed.articlestudio.data.SocialDao
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** يجمع التفاعل الحقيقي حيث تتيحه المنصة (بلوسكي) ويحوّله لساعات نشاط متعلَّمة. */
@Singleton
class Metrics @Inject constructor(private val dao: SocialDao, private val bluesky: BlueskyPublisher) {
    /** يقيس منشورات آخر 14 يوماً ويعيد عدد ما قيس. */
    suspend fun collect(now: Long = System.currentTimeMillis()): Int {
        val jobs = dao.measurable("bluesky", now - 14 * ShareRules.DAY)
        var n = 0
        jobs.groupBy { it.accountId }.forEach { (accId, list) ->
            val acc = dao.account(accId) ?: return@forEach
            list.chunked(25).forEach { chunk ->
                val m = runCatching { bluesky.metrics(acc, chunk.map { it.postRef }) }.getOrDefault(emptyMap())
                chunk.forEach { j -> m[j.postRef]?.let { (l, rp, rr) -> dao.putMetric(MetricEntity(jobId = j.id, articleId = j.articleId, platform = j.platform, likes = l, reposts = rp, replies = rr, postedAt = j.doneAt, measuredAt = now)); n++ } }
            }
        }
        return n
    }

    companion object {
        /** وزن التفاعل: إعجاب 1، رد 2، إعادة نشر 3. */
        fun weight(m: MetricEntity) = m.likes + 2.0 * m.replies + 3.0 * m.reposts

        /** متوسط التفاعل لكل ساعة نشر (ساعة ← متوسط الوزن) وعدد العينات، لمنصة. */
        fun byHour(all: List<MetricEntity>, platform: String, zone: ZoneId): Pair<Map<Int, Double>, Int> {
            val l = all.filter { it.platform == platform && it.postedAt > 0 }
            val map = l.groupBy { Instant.ofEpochMilli(it.postedAt).atZone(zone).hour }.mapValues { (_, v) -> v.map(::weight).average() }
            return map to l.size
        }
    }
}
