package com.sajed.articlestudio.engine

import com.sajed.articlestudio.data.GenSettings
import com.sajed.articlestudio.data.GitHubSettings
import com.sajed.articlestudio.data.ReviewDao
import com.sajed.articlestudio.data.ReviewEntity
import com.sajed.articlestudio.social.Platforms
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
class BackupFile(
    val version: Int = 1,
    val savedAt: Long = 0,
    val parallel: Int = 3,
    val ghRepo: String = "",
    val ghBranch: String = "",
    val activeSite: String = "",
    val sites: List<SiteConfig> = emptyList(),
    val reviews: List<ReviewBackup> = emptyList(),
    val accounts: List<AccountBackup> = emptyList(),
    val shareGaps: Map<String, Int> = emptyMap(),
    val backfill: Boolean = true,
)

/** حساب منصة بلا أسرار: الرموز والجلسات لا تُنسخ أبداً، فيعود الحساب بعد الاستعادة بحاجة دخول أو رمز. */
@Serializable
class AccountBackup(
    val id: String, val platform: String, val label: String, val enabled: Boolean, val dailyCap: Int, val gapMin: Int,
    val winFrom: Int, val winTo: Int, val siteIds: String = "", val extra: String = "{}", val createdAt: Long = 0,
)

@Serializable
class ReviewBackup(
    val siteId: String, val title: String, val remoteUrl: String = "", val publishedAt: Long, val words: Int = 0,
    val provider: String = "", val auto: Int = 0, val metrics: String = "{}", val flags: String = "",
    val rating: Int = 0, val tags: String = "", val notes: String = "", val reviewedAt: Long = 0,
)

/** نسخة احتياطية: المواقع والإعدادات وسجل المراجعات إلى GitHub؛ لا مفاتيح ولا توكن. */
@Singleton
class BackupManager @Inject constructor(
    private val sites: SiteStore, private val gen: GenSettings, private val gh: GitHubSettings,
    private val reviews: ReviewDao, private val client: GitHubClient,
    private val social: com.sajed.articlestudio.data.SocialDao, private val share: com.sajed.articlestudio.social.ShareStore,
) {
    companion object {
        const val BRANCH = "app-backup"
        const val PATH = "backup/articlestudio-backup.json"
        fun encode(b: BackupFile): String = AppJson.encodeToString(BackupFile.serializer(), b)
        fun decode(s: String): BackupFile {
            val b = AppJson.decodeFromString(BackupFile.serializer(), s)
            require(b.version == 1) { "إصدار نسخة غير مدعوم" }
            return b
        }
    }

    suspend fun snapshot(now: Long = System.currentTimeMillis()) = BackupFile(
        savedAt = now, parallel = gen.parallel.value, ghRepo = gh.repo, ghBranch = gh.branch, activeSite = sites.activeId.value,
        sites = sites.sites.value,
        reviews = reviews.all().map { ReviewBackup(it.siteId, it.title, it.remoteUrl, it.publishedAt, it.words, it.provider, it.auto, it.metrics, it.flags, it.rating, it.tags, it.notes, it.reviewedAt) },
        accounts = social.accounts().map { AccountBackup(it.id, it.platform, it.label, it.enabled, it.dailyCap, it.gapMin, it.winFrom, it.winTo, it.siteIds, it.extra, it.createdAt) },
        shareGaps = share.gaps.value, backfill = share.backfill.value,
    )

    suspend fun push(): String {
        val b = snapshot()
        client.putText(gh.repo, BRANCH, PATH, encode(b), "backup: ${b.sites.size} sites, ${b.reviews.size} reviews, ${b.accounts.size} accounts")
        return "حُفظت ${b.sites.size} مواقع و${b.reviews.size} مراجعة و${b.accounts.size} حسابات (بلا أسرار) في ${gh.repo}"
    }

    /** يدمج النسخة مع الموجود: المواقع تُحدَّث بالمعرّف، والمراجعات المكررة (موقع+عنوان) تُتخطّى. */
    suspend fun restore(): String {
        val txt = client.getText(gh.repo, BRANCH, PATH) ?: return "لا توجد نسخة احتياطية في ${gh.repo}"
        val b = decode(txt)
        b.sites.forEach { sites.upsert(it) }
        gen.setParallel(b.parallel)
        if (b.sites.any { it.id == b.activeSite }) sites.setActive(b.activeSite)
        val have = reviews.all().map { it.siteId to it.title }.toHashSet()
        var added = 0
        b.reviews.filter { (it.siteId to it.title) !in have }.forEach {
            val id = reviews.insert(ReviewEntity(
                articleId = -(System.nanoTime() % 1_000_000_000L) - added, siteId = it.siteId, title = it.title, remoteUrl = it.remoteUrl,
                publishedAt = it.publishedAt, words = it.words, provider = it.provider, auto = it.auto, metrics = it.metrics, flags = it.flags,
                rating = it.rating, tags = it.tags, notes = it.notes, reviewedAt = it.reviewedAt,
            ))
            if (id > 0) added++
        }
        val existing = social.accounts().map { it.id }.toHashSet()
        var accs = 0
        b.accounts.filter { it.id !in existing }.forEach { a ->
            val web = Platforms.of(a.platform)?.isWeb != false
            social.upsertAccount(com.sajed.articlestudio.data.SocialAccountEntity(a.id, a.platform, a.label, a.enabled, a.dailyCap, a.gapMin, a.winFrom, a.winTo, a.siteIds,
                "needs_login", if (web) "استُعيد من النسخة: سجّل الدخول" else "استُعيد من النسخة: أدخل الرمز من جديد", 0, a.extra, a.createdAt))
            accs++
        }
        b.shareGaps.forEach { (p, m) -> share.setGap(p, m) }
        share.setBackfill(b.backfill)
        return "استُعيدت ${b.sites.size} مواقع و$added مراجعة و$accs حسابات" + if (accs > 0) " (تحتاج دخولاً أو رمزاً)" else ""
    }
}
