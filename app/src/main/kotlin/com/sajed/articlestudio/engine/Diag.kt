package com.sajed.articlestudio.engine

import android.content.Context
import com.sajed.articlestudio.BuildConfig
import com.sajed.articlestudio.data.GitHubSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

/** انهيار محفوظ محلياً. */
data class CrashInfo(val file: String, val at: Long, val title: String, val text: String)

/** قواعد التشخيص (خالصة وقابلة للاختبار): تنقية الأسرار، أسماء الملفات، الحد الأقصى. */
object DiagRules {
    const val MAX_LOCAL = 60
    private val WHOLE = listOf(
        Regex("gh[pousr]_[A-Za-z0-9]{20,}"), Regex("github_pat_[A-Za-z0-9_]{20,}"), Regex("\\bAIza[0-9A-Za-z_-]{30,}"),
        Regex("\\bsk-[A-Za-z0-9_-]{16,}"), Regex("\\b\\d{8,10}:[A-Za-z0-9_-]{30,}\\b"),
    )
    private val KEYED = listOf(
        Regex("(?i)(bearer\\s+)[A-Za-z0-9._-]{12,}"),
        Regex("(?i)((?:token|apikey|api_key|key|password|passwd|secret|auth|session|cookie)[\"']?\\s*[=:]\\s*[\"']?)[^\\s\"'&,;]{6,}"),
    )

    /** يحذف ما يشبه المفاتيح والرموز وكلمات المرور من أي نص قبل حفظه أو رفعه. */
    fun scrub(s: String): String {
        var out = WHOLE.fold(s) { acc, r -> r.replace(acc, "***") }
        out = KEYED.fold(out) { acc, r -> r.replace(acc) { m -> m.groupValues[1] + "***" } }
        return out
    }

    fun stamp(t: Long): String = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ENGLISH).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(t))
    fun day(t: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(t))
    fun stackOf(e: Throwable): String = StringWriter().also { e.printStackTrace(PrintWriter(it)) }.toString()

    /** ملخص سطر واحد للانهيار: نوع الخطأ ورسالته وأول سطر من كود التطبيق. */
    fun titleOf(stack: String): String {
        val first = stack.lineSequence().firstOrNull().orEmpty().take(140)
        val own = stack.lineSequence().firstOrNull { it.contains("com.sajed.articlestudio") }?.trim()?.removePrefix("at ")?.take(120)
        return listOfNotNull(first, own).joinToString(" ← ")
    }
}

/** يلتقط الانهيارات، ويسجّل إخفاقات النشر، ويرفعها إلى GitHub (فرع app-backup، مجلد diag) ليُصلح السبب من بيانات حقيقية. */
@Singleton
class DiagReporter @Inject constructor(@ApplicationContext private val ctx: Context, private val gh: GitHubSettings, private val client: GitHubClient) {
    private val crashDir get() = File(ctx.filesDir, "diag/crash").also { it.mkdirs() }
    private val outDir get() = File(ctx.filesDir, "diag/out").also { it.mkdirs() }
    private val prefs = ctx.getSharedPreferences("diag", Context.MODE_PRIVATE)
    private val _crashes = MutableStateFlow(load())
    /** انهيارات لم يطّلع عليها المستخدم بعد. */
    val crashes: StateFlow<List<CrashInfo>> = _crashes.asStateFlow()

    /** يثبّت ملتقط الانهيار مرة واحدة؛ يكتب الملف بشكل متزامن ثم يمرّر الانهيار للمعالج الأصلي. */
    fun install() {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { writeCrash(e, t.name, System.currentTimeMillis()) }
            prev?.uncaughtException(t, e)
        }
    }

    fun writeCrash(e: Throwable, thread: String, now: Long) {
        val body = DiagRules.scrub("version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\nthread $thread\ndevice ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE}\n\n" + DiagRules.stackOf(e))
        File(crashDir, "crash-${DiagRules.stamp(now)}.txt").writeText(body)
        File(outDir, "crash-${DiagRules.stamp(now)}.txt").writeText(body)
        trim()
    }

    /** يسجّل إخفاق نشر على منصة مع تشخيص الصفحة (الأزرار الظاهرة والرابط) للرفع لاحقاً. */
    fun recordShare(platform: String, code: String, message: String, diag: String, title: String, now: Long = System.currentTimeMillis()) = record("share-$platform", code, message, diag, title, now)

    /** يسجّل إخفاقاً في أي مرحلة (share-x، generate، blogger) للرفع لاحقاً. */
    fun record(area: String, code: String, message: String, detail: String, title: String, now: Long = System.currentTimeMillis()) {
        val j = buildJsonObject {
            put("at", now); put("version", BuildConfig.VERSION_NAME); put("area", area); put("code", code)
            put("message", message.take(400)); put("title", title.take(120)); put("detail", detail.take(6000))
        }
        File(outDir, "$area-${DiagRules.stamp(now)}.json").writeText(DiagRules.scrub(j.toString()))
        trim()
    }

    private fun trim() {
        listOf(crashDir, outDir).forEach { d -> d.listFiles()?.sortedByDescending { it.name }?.drop(DiagRules.MAX_LOCAL)?.forEach { it.delete() } }
        _crashes.value = load()
    }

    private fun load(): List<CrashInfo> {
        val seen = prefs.getString("seen", "").orEmpty()
        return crashDir.listFiles().orEmpty().filter { it.name > seen }.sortedByDescending { it.name }.map { f ->
            val txt = f.readText()
            CrashInfo(f.name, f.lastModified(), DiagRules.titleOf(txt.substringAfter("\n\n", txt)), txt)
        }
    }

    /** يُخفي الانهيارات المعروضة (تبقى ملفاتها ونسختها على GitHub). */
    fun acknowledge() {
        crashDir.listFiles()?.maxOfOrNull { it.name }?.let { prefs.edit().putString("seen", it).apply() }
        _crashes.value = load()
    }

    val pending: Int get() = outDir.listFiles()?.size ?: 0

    /** يرفع الملفات المعلّقة إلى GitHub ويحذف ما نجح؛ بلا توكن لا يفعل شيئاً ويحتفظ بها. يعيد عدد المرفوع. */
    suspend fun flush(): Int {
        if (gh.token.isBlank() || gh.repo.isBlank()) return 0
        var n = 0
        outDir.listFiles()?.sortedBy { it.name }?.take(20)?.forEach { f ->
            val day = DiagRules.day(f.lastModified())
            val ok = runCatching { client.putText(gh.repo, BackupManager.BRANCH, "diag/$day/${f.name}", f.readText(), "diag: ${f.name}") }.isSuccess
            if (ok) { f.delete(); n++ } else return n
        }
        return n
    }
}
