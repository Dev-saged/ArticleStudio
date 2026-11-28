package com.sajed.articlestudio.social

import android.content.Context
import com.sajed.articlestudio.data.ArticleDao
import com.sajed.articlestudio.data.SecretStore
import com.sajed.articlestudio.data.ShareJobEntity
import com.sajed.articlestudio.data.SocialAccountEntity
import com.sajed.articlestudio.data.SocialDao
import com.sajed.articlestudio.engine.AppJson
import com.sajed.articlestudio.engine.PubState
import com.sajed.articlestudio.engine.SiteStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/** الحسابات وطابور المشاركة: التسجيل بعد نشر كل مقال، دون تكرار (مقال × حساب). */
@Singleton
class ShareStore @Inject constructor(
    @ApplicationContext private val ctx: Context, private val dao: SocialDao, private val sites: SiteStore, private val secrets: SecretStore, private val arts: ArticleDao,
    private val perf: com.sajed.articlestudio.engine.Performance? = null,
) {
    private val zone get() = java.time.ZoneId.systemDefault()
    private fun approvalOf(a: SocialAccountEntity) = if (a.mode == "approve") "pending" else "auto"

    val accounts = dao.observeAccounts()
    val jobs = dao.observeJobs()
    val marks = dao.observeMarks()
    val shareable = arts.observeShareable()

    private val prefs = ctx.getSharedPreferences("social", Context.MODE_PRIVATE)
    private val _backfill = MutableStateFlow(prefs.getBoolean("backfill", true))
    val backfill: StateFlow<Boolean> = _backfill.asStateFlow()
    fun setBackfill(v: Boolean) { prefs.edit().putBoolean("backfill", v).apply(); _backfill.value = v }

    /** يضيف للطابور المقالات المنشورة سابقاً ولم تُسجَّل لحساب، بترتيب النشر الأقدم أولاً وبقدر ما تبقى من السقف اليومي. */
    suspend fun catchUp(now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault(), r: Random = Random): Int {
        if (!_backfill.value) return 0
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
        val cands = arts.shareCandidates()
        var n = 0
        for (a in dao.accounts()) {
            if (!a.enabled || a.status == "needs_login") continue
            var left = a.dailyCap - dao.doneSince(a.id, today) - dao.pendingOf(a.id)
            if (left <= 0) continue
            val seen = dao.articleIdsOf(a.id).toHashSet()
            for (c in cands) {
                if (left <= 0) break
                if (c.id in seen) continue
                val site = sites.get(c.siteId)
                if (!site.share || PubState.of(site.pubState) == PubState.Draft) continue
                if (a.siteIds.isNotBlank() && c.siteId !in a.siteIds.split(",")) continue
                val at = if (smartOn(a.platform)) Scheduler.slot(now + 60_000L, preferredHours(a.platform), a.winFrom, a.winTo, a.gapMin, dao.pendingTimes(a.id), zone, r) else now + r.nextLong(60_000L, 4 * 60_000L)
                if (dao.insertJob(ShareJobEntity(articleId = c.id, siteId = c.siteId, accountId = a.id, platform = a.platform, url = c.remoteUrl, title = c.title, runAt = at, createdAt = now, approval = approvalOf(a))) > 0) { n++; left-- }
            }
        }
        if (n > 0) runCatching { ShareScheduler.kick(ctx, 60_000L) }
        return n
    }

    /** مشاركة مقال منشور الآن على الحسابات المفعّلة (يُعيد جدولة ما فشل أو تُخطّي). يعيد عدد المهام الجديدة أو المعاد جدولتها. */
    suspend fun shareNow(articleId: Long, now: Long = System.currentTimeMillis()): Int {
        val c = arts.shareCandidates().firstOrNull { it.id == articleId } ?: return 0
        val existing = dao.jobsOfArticle(articleId).associateBy { it.accountId }
        var n = 0
        for (a in dao.accounts()) {
            if (!a.enabled || (a.siteIds.isNotBlank() && c.siteId !in a.siteIds.split(","))) continue
            val j = existing[a.id]
            if (j == null) { if (dao.insertJob(ShareJobEntity(articleId = c.id, siteId = c.siteId, accountId = a.id, platform = a.platform, url = c.remoteUrl, title = c.title, runAt = now, createdAt = now, approval = "approved")) > 0) n++ }
            else if (j.status == "failed" || j.status == "skipped" || j.status == "needs_you") { dao.updateJob(j.copy(status = "pending", runAt = now, error = "", attempts = 0)); n++ }
        }
        if (n > 0) runCatching { ShareScheduler.kick(ctx, 0) }
        return n
    }

    /** يحدّث بيانات حساب api (المعرّف/الهدف، والسر إن لم يكن فارغاً) ويعيده إلى حالة «لم يُفحص». */
    suspend fun setCredentials(id: String, extra: Map<String, String>, secret: String) {
        val a = dao.account(id) ?: return
        val merged = extraOf(a).mapValues { it.value.jsonPrimitive.contentOrNull.orEmpty() } + extra.filterValues { it.isNotBlank() }.mapValues { it.value.trim() }
        dao.upsertAccount(a.copy(extra = AppJson.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), buildJsonObject { merged.forEach { (k, v) -> put(k, v) } }), status = "new", statusNote = ""))
        if (secret.isNotBlank()) secrets.put("soc.$id", secret.trim())
    }

    /** يضيف مهام لكل حساب مؤهل. المسودة لا تُشارك (رابطها غير عام)، والمجدول يُشارك بعد موعد نشره. */
    suspend fun enqueue(articleId: Long, siteId: String, url: String, title: String, publishAt: Instant?, state: PubState, now: Long = System.currentTimeMillis(), r: Random = Random): Int {
        if (state == PubState.Draft || !url.startsWith("http") || !sites.get(siteId).share) return 0
        var n = 0
        for (a in dao.accounts()) {
            if (!a.enabled || (a.siteIds.isNotBlank() && siteId !in a.siteIds.split(","))) continue
            val base = if (state == PubState.Scheduled) (publishAt?.toEpochMilli() ?: now) + 5 * 60_000L else now
            val at = base + r.nextLong(2 * 60_000L, 8 * 60_000L)
            if (dao.insertJob(ShareJobEntity(articleId = articleId, siteId = siteId, accountId = a.id, platform = a.platform, url = url, title = title, runAt = at, createdAt = now, approval = approvalOf(a))) > 0) n++
        }
        if (n > 0) runCatching { ShareScheduler.kick(ctx, 2 * 60_000L) }
        return n
    }

    suspend fun addAccount(platform: String, label: String, extra: Map<String, String>, secret: String, now: Long = System.currentTimeMillis()): String {
        val id = UUID.randomUUID().toString().take(8)
        val spec = Platforms.of(platform) ?: throw IllegalArgumentException("منصة غير معروفة")
        dao.upsertAccount(SocialAccountEntity(
            id = id, platform = platform, label = label.trim().ifEmpty { spec.name }.take(40), enabled = true, dailyCap = 3, gapMin = 20, winFrom = 8, winTo = 23,
            siteIds = "", status = if (spec.isWeb) "needs_login" else "new", statusNote = if (spec.isWeb) "سجّل الدخول لأول مرة" else "", lastOkAt = 0,
            extra = AppJson.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), buildJsonObject { extra.forEach { (k, v) -> put(k, v.trim()) } }), createdAt = now,
        ))
        if (secret.isNotBlank()) secrets.put("soc.$id", secret.trim())
        return id
    }

    suspend fun update(a: SocialAccountEntity) = dao.upsertAccount(a.copy(
        label = a.label.trim().take(40), dailyCap = a.dailyCap.coerceIn(1, 20), gapMin = a.gapMin.coerceIn(1, 720), winFrom = a.winFrom.coerceIn(0, 24), winTo = a.winTo.coerceIn(0, 24),
        approveMin = a.approveMin.coerceIn(0, 1440), resharePerDay = a.resharePerDay.coerceIn(0, 5), mode = if (a.mode == "approve") "approve" else "auto"))

    // ── الجدولة الموزونة ──
    private val _smart = MutableStateFlow(Platforms.all.associate { it.id to prefs.getBoolean("smart.${it.id}", true) })
    /** لكل منصة: هل يُجدول القديم والمعاد على ساعات النشاط (true) أم فوراً داخل نافذتك (false). */
    val smart: StateFlow<Map<String, Boolean>> = _smart.asStateFlow()
    fun setSmart(platform: String, on: Boolean) { prefs.edit().putBoolean("smart.$platform", on).apply(); _smart.value = _smart.value + (platform to on) }
    private fun smartOn(p: String) = _smart.value[p] != false
    private suspend fun learned(p: String) = Metrics.byHour(dao.metrics(), p, zone)
    private suspend fun preferredHours(p: String): List<Int> { val (m, n) = learned(p); return Scheduler.hours(p, m, n) }
    suspend fun explainSchedule(p: String): String { val (m, n) = learned(p); return Scheduler.explain(p, m, n, Platforms.of(p)?.name.orEmpty()) }

    // ── الاعتماد ──
    /** يعتمد كل منشورات المقال المنتظرة اعتماداً وينشرها الآن. */
    suspend fun approveArticle(articleId: Long, now: Long = System.currentTimeMillis()): Int = dao.approveArticle(articleId, now).also { if (it > 0) runCatching { ShareScheduler.kick(ctx, 0) } }

    // ── إعادة نشر المقالات الدائمة ──
    /**
     * يضيف لكل حساب حتى حصته اليومية من المقالات الدائمة: بعد 45 يوماً من نشرها ومن آخر مشاركة لها على الحساب،
     * وبحد 3 إعادات للمقال، الأعلى أداءً أولاً. لا تُحسب من السقف اليومي للجديد.
     */
    suspend fun reshareTick(now: Long = System.currentTimeMillis(), r: Random = Random): Int {
        if (!_backfill.value) return 0
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
        val pool = dao.evergreen()
        if (pool.isEmpty()) return 0
        val scores = runCatching { perf?.articleScores() }.getOrNull().orEmpty()
        val ordered = pool.sortedWith(compareByDescending<com.sajed.articlestudio.data.EvergreenRow> { scores[it.id] ?: 0.0 }.thenBy { it.publishedAt })
        var n = 0
        for (a in dao.accounts()) {
            if (!a.enabled || a.status == "needs_login" || a.resharePerDay <= 0) continue
            var left = a.resharePerDay - dao.reshareSince(a.id, today)
            for (c in ordered) {
                if (left <= 0) break
                if (now - c.publishedAt < RESHARE_AFTER) continue
                val site = sites.get(c.siteId)
                if (!site.share || PubState.of(site.pubState) == PubState.Draft) continue
                if (a.siteIds.isNotBlank() && c.siteId !in a.siteIds.split(",")) continue
                val prev = dao.sharesOf(c.id, a.id)
                if (prev.isEmpty() || prev.any { it.status == "pending" || it.status == "running" }) continue
                if (prev.count { it.kind == "reshare" } >= MAX_RESHARES) continue
                if (now - prev.maxOf { maxOf(it.doneAt, it.createdAt) } < RESHARE_AFTER) continue
                val at = Scheduler.slot(now + 60_000L, preferredHours(a.platform), a.winFrom, a.winTo, a.gapMin, dao.pendingTimes(a.id), zone, r)
                val round = prev.maxOf { it.round } + 1
                if (dao.insertJob(ShareJobEntity(articleId = c.id, siteId = c.siteId, accountId = a.id, platform = a.platform, url = c.remoteUrl, title = c.title, runAt = at, createdAt = now, kind = "reshare", round = round, approval = approvalOf(a))) > 0) { n++; left-- }
            }
        }
        if (n > 0) runCatching { ShareScheduler.kick(ctx, 60_000L) }
        return n
    }

    suspend fun remove(id: String) { dao.deleteJobsOf(id); dao.deleteAccount(id); secrets.put("soc.$id", ""); secrets.put("soc.cookies.$id", "") }

    suspend fun markLoggedIn(id: String, now: Long = System.currentTimeMillis()) { dao.markOk(id, now); dao.requeueLogin(id, now) }

    suspend fun retry(jobId: Long, now: Long = System.currentTimeMillis()) = publishNow(jobId, now)

    /** ينشر منشوراً الآن متجاوزاً السقف اليومي والفاصل ونافذة الساعات (طلب صريح من المستخدم). */
    suspend fun publishNow(jobId: Long, now: Long = System.currentTimeMillis()): Boolean {
        val j = dao.job(jobId) ?: return false
        if (j.status == "done" || j.status == "running") return false
        dao.updateJob(j.copy(status = "pending", runAt = now, error = "", attempts = 0, forced = true, approval = "approved"))
        runCatching { ShareScheduler.kick(ctx, 0) }
        return true
    }

    private val _gaps = MutableStateFlow(Platforms.all.associate { it.id to prefs.getInt("gap.${it.id}", 1) })
    /** الفاصل بالدقائق بين منشورين عند «نشر الكل»، لكل منصة. */
    val gaps: StateFlow<Map<String, Int>> = _gaps.asStateFlow()
    fun setGap(platform: String, minutes: Int) {
        val m = minutes.coerceIn(1, 120)
        prefs.edit().putInt("gap.$platform", m).apply(); _gaps.value = _gaps.value + (platform to m)
    }

    /** يجدول كل منشورات المنصة غير المنشورة بفاصل ثابت بين كل منشور وتاليه ويبدأ فوراً. يعيد العدد. */
    suspend fun publishAll(platform: String, gapMin: Int, now: Long = System.currentTimeMillis()): Int {
        val m = gapMin.coerceIn(1, 120); setGap(platform, m)
        val list = dao.toPublish(platform)
        list.forEachIndexed { i, j -> dao.updateJob(j.copy(status = "pending", runAt = now + i * m * 60_000L, error = "", attempts = 0, forced = true, approval = "approved")) }
        if (list.isNotEmpty()) runCatching { ShareScheduler.kick(ctx, 0) }
        return list.size
    }

    /** يوقف النشر الفوري لمنصة: ما لم يُنشر يعود لقواعد الحساب (سقف/فاصل/نافذة). */
    suspend fun stopForced(platform: String) = dao.unforce(platform)

    val stats = dao.observeStats()
    val needs = dao.observeAllNeeds()
    fun doneSince(since: Long) = dao.observeDoneSince(since)
    fun ofArticle(articleId: Long) = dao.observeOfArticle(articleId)
    /** صفحة من منشورات منصة: tab 0 منتظرة، 1 تحتاجك، 2 السجل. */
    fun page(platform: String, tab: Int, page: Int, size: Int = PAGE) = when (tab) {
        1 -> dao.observeNeeds(platform, size, page * size)
        2 -> dao.observeHistory(platform, size, page * size)
        else -> dao.observeWaiting(platform, size, page * size)
    }
    suspend fun setText(jobId: Long, text: String) = dao.setText(jobId, text.trim().take(4000))

    suspend fun skip(jobId: Long) { dao.job(jobId)?.let { dao.updateJob(it.copy(status = "skipped")) } }

    companion object { const val PAGE = 20; const val RESHARE_AFTER = 45L * 24 * 3_600_000; const val MAX_RESHARES = 3 }
}
