package com.sajed.articlestudio.engine

import android.content.IntentSender
import com.sajed.articlestudio.data.ArticleDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

class PublishReport(
    val ok: Int = 0, val skipped: Int = 0, val failed: List<String> = emptyList(), val urls: List<String> = emptyList(),
    val state: PubState = PubState.Draft, val consent: IntentSender? = null, val fatal: String? = null, val retryable: Boolean = false,
) { val total get() = ok + skipped + failed.size }

/** قطعة نشر: العنصر مع معرّف المقال المحلي إن وُجد لتسجيل رابطه ومنع تكرار نشره. */
class PublishEntry(val item: PublishItem, val articleId: Long? = null)

@Singleton
class PublishManager @Inject constructor(
    private val http: OkHttpClient, private val sites: SiteStore,
    private val arts: ArticleDao, private val auth: GoogleAuth, private val blog: BlogIndex, private val reviews: ReviewStore,
    private val share: com.sajed.articlestudio.social.ShareStore,
    private val diag: DiagReporter? = null,
) {
    fun enabled(site: SiteConfig) = site.pubMode == "google"

    /** يبني الناشر المناسب؛ لوضع جوجل يلزم رمز وصول صالح (Consent يعيده كتقرير). */
    private suspend fun build(site: SiteConfig): Pair<BlogPublisher?, PublishReport?> = when (site.pubMode) {
        "google" -> when (val r = auth.authorize(site.googleAccount.ifBlank { null })) {
            is GoogleAuth.Result.Token -> {
                if (site.googleAccount.isBlank() && !r.email.isNullOrBlank()) sites.upsert(site.copy(googleAccount = r.email))
                GooglePublisher(http, { r.token }, site.url) to null
            }
            is GoogleAuth.Result.Consent -> null to PublishReport(consent = r.sender, fatal = "يلزم ربط حساب جوجل أولاً")
            is GoogleAuth.Result.Failure -> null to PublishReport(fatal = r.message)
        }
        else -> null to PublishReport(fatal = "النشر المباشر غير مفعّل لهذا الموقع")
    }

    /** يملأ مواعيد النشر للمقالات القديمة من بلوجر على دفعات؛ يستأنف من حيث توقف. يعيد عدد ما مُلئ. */
    suspend fun fillDates(batch: Int = 20): Int {
        var n = 0
        val gaps = arts.missingDates(batch)
        val pubs = HashMap<String, GooglePublisher?>()
        for (g in gaps) {
            val site = sites.get(g.siteId)
            val p = pubs.getOrPut(site.id) { if (site.pubMode == "google") (build(site).first as? GooglePublisher) else null }
            if (p == null) continue
            val at = try { p.publishedOf(g.remoteUrl) } catch (e: CancellationException) { throw e } catch (e: Exception) { null } ?: break
            arts.setPublished(g.id, if (at > 0) at else -1); n++
            delay(250)
        }
        return n
    }

    suspend fun test(site: SiteConfig): Result<String> {
        val (p, rep) = build(site)
        if (p == null) return Result.failure(PublishException(rep?.fatal ?: "غير مفعّل"))
        return try { Result.success(p.test()) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
    }

    /** ينشر العناصر تباعاً. فشل عنصر لا يوقف البقية، أما خطأ الصلاحية فيوقف كل شيء. */
    suspend fun publish(siteId: String, entries: List<PublishEntry>, recheck: Boolean = false, step: (Int, Int) -> Unit = { _, _ -> }): PublishReport {
        val site = sites.get(siteId)
        val state = PubState.of(site.pubState)
        val (p, rep) = build(site)
        if (p == null) return rep ?: PublishReport(fatal = "غير مفعّل")
        var ok = 0; var skipped = 0
        val failed = ArrayList<String>(); val urls = ArrayList<String>()
        entries.forEachIndexed { i, e ->
            step(i, entries.size)
            val local = e.articleId?.let { arts.byId(it) } ?: arts.byTitle(site.id, e.item.title)
            if (local != null && local.remoteUrl.isNotEmpty()) { skipped++; return@forEachIndexed }
            try {
                val r = p.publish(e.item, state, recheck)
                ok++; if (r.url.isNotEmpty()) urls += r.url
                val pubAt = r.published.takeIf { it > 0 } ?: (if (state == PubState.Scheduled) e.item.at?.toEpochMilli() else null) ?: System.currentTimeMillis()
                (e.articleId ?: local?.id)?.let {
                    arts.setRemote(it, r.url.ifEmpty { "published" }); if (state != PubState.Draft) arts.setPublished(it, pubAt); runCatching { reviews.record(it) }
                    if (r.url.startsWith("http")) runCatching { share.enqueue(it, site.id, r.url, e.item.title, if (state == PubState.Scheduled) java.time.Instant.ofEpochMilli(pubAt) else e.item.at, state) }
                }
                if (i < entries.lastIndex) delay(400)
            } catch (x: CancellationException) { throw x } catch (x: PublishException) {
                runCatching { diag?.record("blogger", if (x.auth) "auth" else "publish", x.message.orEmpty(), site.url, e.item.title) }
                if (x.auth) return PublishReport(ok, skipped, failed + "${e.item.title}: ${x.message}", urls, state, fatal = x.message)
                failed += "${e.item.title}: ${x.message}"
            } catch (x: Exception) { failed += "${e.item.title}: ${clamp(x.message, 80)}" }
        }
        step(entries.size, entries.size)
        if (ok > 0) runCatching { blog.refresh(site.url, force = true) }
        return PublishReport(ok, skipped, failed, urls, state)
    }

    /** ينشر محتوى ملف XML (مُصدَّر سابقاً أو مختار يدوياً). */
    suspend fun publishXml(siteId: String, xml: String, step: (Int, Int) -> Unit = { _, _ -> }): PublishReport {
        val items = try { XmlImport.parse(xml) } catch (e: Exception) { return PublishReport(fatal = "الملف ليس XML صالحاً بصيغة بلوجر") }
        if (items.isEmpty()) return PublishReport(fatal = "لا تدوينات داخل الملف")
        return publish(siteId, items.map { PublishEntry(it) }, step = step)
    }
}
