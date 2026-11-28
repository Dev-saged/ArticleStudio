package com.sajed.articlestudio.social

import com.sajed.articlestudio.engine.ChatMessage
import com.sajed.articlestudio.engine.ChatOpts
import com.sajed.articlestudio.engine.ProviderEngine
import com.sajed.articlestudio.data.ProviderStore
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

/** مصدر نص لكل منصة لمقال واحد (استدعاء واحد لكل المنصات). avoid: صياغات سابقة يجب الابتعاد عنها (إعادة النشر). */
interface TextSource {
    suspend fun texts(title: String, desc: String, points: List<String>, url: String, labels: List<String>, platforms: Set<String>, avoid: List<String> = emptyList()): Map<String, String>
}

/** قواعد النص لكل منصة (خالصة وقابلة للاختبار): الأسلوب، القالب الاحتياطي، والحراس. */
object PlatformText {
    /** تعليمة الأسلوب لكل منصة كما تُرسل للمزود. */
    val STYLE = mapOf(
        "x" to "تغريدة واحدة قوية حتى 230 حرفاً: خطّاف ثم سؤال قصير، بلا وسوم داخل النص",
        "linkedin" to "منشور مهني من 3 فقرات قصيرة (فكرة، لماذا تهم، ما يستفيده القارئ) بأسطر قصيرة، حتى 900 حرف",
        "instagram" to "خطّاف في السطر الأول ثم 3 نقاط قصيرة تبدأ بشرطة ثم سطر «الرابط في البايو»، حتى 900 حرف",
        "facebook" to "سؤال افتتاحي يلامس القارئ ثم نقطتان قصيرتان، حتى 500 حرف",
        "threads" to "جملتان حواريتان قصيرتان حتى 300 حرف",
        "telegram" to "عنوان في السطر الأول ثم 3 نقاط قصيرة تبدأ بشرطة، حتى 700 حرف",
        "bluesky" to "جملة أو جملتان مركزتان حتى 220 حرفاً",
    )

    /** قالب ثابت يُستعمل حين يتعذّر المزود أو يُرفض نصه؛ لا يحتوي إلا ما في العنوان والوصف والنقاط. */
    fun template(platform: String, title: String, desc: String, points: List<String>, variant: Int = 0): String {
        val d = desc.trim().takeIf { it.isNotEmpty() && it != title }
        val pts = points.map { it.trim() }.filter { it.length in 8..120 }.take(3)
        val lead = if (variant % 2 == 1 && d != null) d else title
        val second = if (variant % 2 == 1) title else d
        return when (platform) {
            "x", "bluesky", "threads" -> lead
            "linkedin" -> listOfNotNull(lead, second, pts.takeIf { it.isNotEmpty() }?.joinToString("\n") { "- $it" }).joinToString("\n\n")
            "instagram" -> listOfNotNull(lead, pts.takeIf { it.isNotEmpty() }?.joinToString("\n") { "- $it" }, "الرابط في البايو").joinToString("\n\n")
            "telegram" -> listOfNotNull(lead, pts.takeIf { it.isNotEmpty() }?.joinToString("\n") { "- $it" } ?: second).joinToString("\n\n")
            else -> listOfNotNull(lead, second).joinToString("\n\n")
        }
    }

    /** يفك JSON بمفتاح لكل منصة (يتسامح مع نص قبله أو بعده). */
    fun parse(raw: String): Map<String, String> {
        val start = raw.indexOf('{'); val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return emptyMap()
        val o = runCatching { Json { isLenient = true }.parseToJsonElement(raw.substring(start, end + 1)) as? JsonObject }.getOrNull() ?: return emptyMap()
        return o.mapNotNull { (k, v) -> runCatching { v.jsonPrimitive.contentOrNull }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }?.let { k.lowercase() to it } }.toMap()
    }

    private val noise = Regex("(?i)https?://\\S+|#\\S+")

    /** تشابه كلمات بين نصين (0..1) لمنع تكرار صياغة سابقة. */
    fun similarity(a: String, b: String): Double {
        val ta = ShareText.tokens(noise.replace(a, " ")); val tb = ShareText.tokens(noise.replace(b, " "))
        if (ta.isEmpty() || tb.isEmpty()) return 0.0
        return ta.intersect(tb).size.toDouble() / minOf(ta.size, tb.size)
    }

    /** يقبل نص المزود فقط إن بقي وفياً للمقال، ولم يخترع أرقاماً، ولم يكرر صياغة سابقة؛ ويضيف الرابط والوسوم بحد المنصة. */
    fun accept(spec: PlatformSpec, raw: String?, title: String, source: String, url: String, labels: List<String>, avoid: List<String>): String? {
        val t = raw?.replace(noise, "")?.replace(Regex("[ \\t]+"), " ")?.trim().orEmpty()
        if (t.length < 20) return null
        // يُقبل النص إن لامس العنوان أو كانت أغلب كلماته من المقال نفسه
        if (ShareText.overlap(t, title) < 0.15 && ShareText.overlap(title + " " + source, t) < 0.5) return null
        if (ShareText.inventedNumber(t, title + " " + source)) return null
        if (avoid.any { similarity(t, it) >= 0.5 }) return null
        return ShareText.compose(spec, t, url, labels)
    }

    /** النص النهائي لمنصة: المقبول من المزود أو القالب (مع تبديل الأسلوب إن شابه ما سبق). */
    fun finalFor(spec: PlatformSpec, raw: String?, title: String, desc: String, points: List<String>, url: String, labels: List<String>, avoid: List<String>): String {
        accept(spec, raw, title, desc + " " + points.joinToString(" "), url, labels, avoid)?.let { return it }
        for (v in 0..3) {
            val t = template(spec.id, title, desc, points, v)
            if (avoid.none { similarity(t, it) >= 0.5 }) return ShareText.compose(spec, t, url, labels)
        }
        return ShareText.compose(spec, template(spec.id, title, desc, points, 1), url, labels)
    }
}

/** يكتب نصاً مختلفاً لكل منصة باستدعاء مزود واحد؛ عند التعذّر يعيد خريطة فارغة فتُستعمل القوالب. */
@Singleton
class PlatformWriter @Inject constructor(private val engine: ProviderEngine, private val providers: ProviderStore) : TextSource {
    override suspend fun texts(title: String, desc: String, points: List<String>, url: String, labels: List<String>, platforms: Set<String>, avoid: List<String>): Map<String, String> {
        if (platforms.isEmpty() || providers.readySpecs().isEmpty()) return emptyMap()
        val sys = "أنت محرر منصات اجتماعية عربي محترف. تكتب لكل منصة بأسلوبها، بلغة عربية سليمة، بصدق ودون مبالغة، " +
            "ولا تضيف أي معلومة أو رقم أو اسم غير موجود في المادة. بلا رموز تعبيرية ولا روابط ولا وسوم."
        val usr = buildString {
            append("العنوان: $title\nالوصف: $desc\n")
            if (points.isNotEmpty()) append("نقاط من المقال:\n" + points.take(6).joinToString("\n") { "- $it" } + "\n")
            append("المطلوب لكل منصة:\n")
            platforms.forEach { p -> append("$p: ${PlatformText.STYLE[p] ?: "نص قصير"}\n") }
            if (avoid.isNotEmpty()) append("هذه صياغات نُشرت سابقاً لهذا المقال؛ اكتب زاوية مختلفة تماماً عنها:\n" + avoid.take(4).joinToString("\n") { "- ${it.take(160)}" } + "\n")
            append("أعد كائن JSON فقط مفاتيحه: ${platforms.joinToString(", ")}.")
        }
        return try {
            val r = engine.chat(listOf(ChatMessage("system", sys), ChatMessage("user", usr)), ChatOpts(temp = 0.8, max = 2200, timeoutMs = 90_000, validate = { t ->
                if (PlatformText.parse(t).keys.intersect(platforms).isEmpty()) throw com.sajed.articlestudio.engine.ValidationFail("لا نصوص")
            }))
            PlatformText.parse(r.text)
        } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyMap() }
    }
}
