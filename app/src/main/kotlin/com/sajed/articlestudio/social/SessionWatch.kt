package com.sajed.articlestudio.social

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sajed.articlestudio.data.SocialAccountEntity
import com.sajed.articlestudio.data.SocialDao
import com.sajed.articlestudio.engine.DiagReporter
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** فحص يومي لجلسات الحسابات ورموزها: ينبّه قبل أن تتوقف المنشورات، لا بعدها. */
@Singleton
class SessionWatch @Inject constructor(
    private val dao: SocialDao, private val web: WebSessionPublisher, private val tg: TelegramPublisher, private val bs: BlueskyPublisher, private val notifier: ShareNotifier,
) {
    var publisherFor: (SocialAccountEntity) -> SocialPublisher = { a -> when (a.platform) { "telegram" -> tg; "bluesky" -> bs; else -> web } }

    /** يعيد الحسابات التي صارت تحتاج دخولاً في هذا الفحص. أخطاء الشبكة لا تغيّر الحالة. */
    suspend fun run(now: Long = System.currentTimeMillis()): List<SocialAccountEntity> {
        val broken = ArrayList<SocialAccountEntity>()
        for (a in dao.accounts()) {
            if (!a.enabled) continue
            try {
                publisherFor(a).check(a)
                if (a.status != "ok") dao.markOk(a.id, now)
            } catch (e: ShareException) {
                when {
                    e.code == "login_required" -> { if (a.status != "needs_login") broken += a; dao.setStatus(a.id, "needs_login", e.message.orEmpty()) }
                    e.code == "rejected" -> dao.setStatus(a.id, "attention", e.message.orEmpty())
                }
            } catch (_: Exception) {}
        }
        if (broken.isNotEmpty()) notifier.notify(2900, if (broken.size == 1) "${broken[0].label}: يلزم تسجيل الدخول" else "${broken.size} حسابات تحتاج تسجيل دخول",
            "افتح التطبيق ← المنصات وسجّل الدخول قبل موعد المنشورات القادمة")
        return broken
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WatchEntry { fun watchSessions(): SessionWatch; fun watchDiag(): DiagReporter; fun watchPublish(): com.sajed.articlestudio.engine.PublishManager; fun watchMetrics(): Metrics }

object WatchScheduler {
    fun ensure(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("session-watch", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WatchWorker>(24, TimeUnit.HOURS, 3, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
        WorkManager.getInstance(ctx).enqueueUniqueWork("watch-once", androidx.work.ExistingWorkPolicy.KEEP,
            androidx.work.OneTimeWorkRequestBuilder<WatchWorker>().setInitialDelay(2, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }
}

class WatchWorker(private val ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val e = EntryPointAccessors.fromApplication(ctx, WatchEntry::class.java)
        runCatching { e.watchSessions().run() }
        runCatching { e.watchDiag().flush() }
        runCatching { repeat(10) { if (e.watchPublish().fillDates() == 0) return@runCatching } }
        runCatching { e.watchMetrics().collect() }
        return Result.success()
    }
}
