package com.sajed.articlestudio.ui

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.github.takahirom.roborazzi.captureRoboImage
import com.sajed.articlestudio.MainActivity
import com.sajed.articlestudio.data.ArticleDao
import com.sajed.articlestudio.data.ArticleEntity
import com.sajed.articlestudio.data.SocialDao
import com.sajed.articlestudio.engine.AppJson
import com.sajed.articlestudio.engine.Article
import com.sajed.articlestudio.engine.PubState
import com.sajed.articlestudio.engine.SiteStore
import com.sajed.articlestudio.engine.sampleArticle
import com.sajed.articlestudio.social.ShareStore
import androidx.test.core.app.ApplicationProvider
import com.sajed.articlestudio.data.SecretStore
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import javax.inject.Inject

/** يفتح التطبيق الحقيقي (Hilt + Room) ويتنقّل بين كل الشاشات كما يفعل المستخدم؛ أي انهيار يُفشل الاختبار، وتُحفظ صورة لكل شاشة. */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = HiltTestApplication::class, qualifiers = "w380dp-h820dp-xhdpi")
class ScreensRunTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

    /** Keystore غير متاح في Robolectric: مخزن أسرار في الذاكرة. */
    @BindValue @JvmField val secrets: SecretStore = object : SecretStore(ApplicationProvider.getApplicationContext()) {
        private val mem = HashMap<String, String>()
        override fun put(name: String, value: String) { if (value.isEmpty()) mem.remove(name) else mem[name] = value }
        override fun get(name: String) = mem[name].orEmpty()
        override fun has(name: String) = mem.containsKey(name)
    }

    @Inject lateinit var share: ShareStore
    @Inject lateinit var social: SocialDao
    @Inject lateinit var arts: ArticleDao
    @Inject lateinit var sites: SiteStore

    @Before fun seed() = runBlocking {
        hilt.inject()
        sites.upsert(sites.active().copy(share = true, pubState = "live"))
        val id = share.addAccount("telegram", "قناتي", mapOf("chat" to "@c"), "tok").also { social.markOk(it, 1) }
        repeat(25) { i ->
            val a = sampleArticle(title = "مقال تجريبي رقم ${i + 1} عن الهواتف الذكية والتقنية")
            val aid = arts.upsert(ArticleEntity(jobId = 1, idx = i, title = a.title, slug = "s$i", status = if (i < 20) "exported" else "ready", updatedAt = 1, data = AppJson.encodeToString(Article.serializer(), a),
                siteId = sites.activeId.value, remoteUrl = if (i < 20) "https://b.example/p/$i.html" else ""))
            if (i < 20) share.enqueue(aid, sites.activeId.value, "https://b.example/p/$i.html", a.title, null, PubState.Live, now = 0)
        }
        val bs = share.addAccount("bluesky", "بلوسكي", mapOf("handle" to "me.bsky.social"), "pw").also { social.markOk(it, 1) }
        social.upsertAccount(social.account(bs)!!.copy(mode = "approve", approveMin = 0))
        (0 until 3).forEach { i -> arts.byId((i + 1).toLong())?.let { share.enqueue(it.id, sites.activeId.value, "https://b.example/p/$i.html", it.title, null, PubState.Live, now = 0) } }
        check(id.isNotEmpty())
    }

    /** Room يسلّم النتائج من خيط خلفي حقيقي لا تنتظره ساعة الاختبار: نعطيه وقتاً فعلياً بين التقدّمات. */
    private fun settle() { repeat(4) { Thread.sleep(250); rule.mainClock.advanceTimeBy(400); rule.waitForIdle() } }
    private fun shot(name: String) { settle(); rule.onRoot().captureRoboImage("build/outputs/roborazzi/screen_$name.png") }
    private fun text(t: String): SemanticsNodeInteraction = rule.onAllNodesWithText(t, substring = true, useUnmergedTree = true).onFirst()
    private fun desc(d: String): SemanticsNodeInteraction = rule.onAllNodesWithContentDescription(d, useUnmergedTree = true).onFirst()
    private fun back() { androidx.test.espresso.Espresso.pressBackUnconditionally(); settle() }

    @Test fun everyScreenOpensAndResponds() {
        rule.mainClock.autoAdvance = false
        shot("01_line")
        desc("يحتاجك").performClick(); shot("02_needs"); back()
        text("ولّد مقالات جديدة").performClick(); shot("03_generate_sheet"); back()

        desc("المقالات").performClick(); shot("04_articles")
        text("مقال تجريبي رقم 25").performClick(); shot("05_article_detail"); back()
        text("جاهزة").performClick(); settle(); text("مقال تجريبي رقم 21").assertExists(); text("الكل").performClick(); settle()
        text("لوحة").performClick(); shot("06_articles_board")
        text("تقويم").performClick(); shot("06b_articles_calendar")
        text("قائمة").performClick(); settle()
        text("مقال تجريبي رقم 20 ").performClick(); shot("06c_article_share_preview"); back()

        desc("المنصات").performClick(); shot("07_platforms")
        text("تيليغرام").performClick(); shot("08_platform_page")
        text("نشر الكل").performClick(); shot("09_publish_all_sheet"); back()
        desc("إعدادات المنصة").performClick(); shot("10_platform_settings"); back(); back()
        text("بلوسكي").performClick(); shot("10b_platform_approval"); back()

        desc("المزيد").performClick(); shot("11_more")
        text("التشغيل وسجل العمليات").performClick(); shot("12_run"); back()
        text("المواقع").performClick(); shot("13_sites"); back()
        text("المزودون").performClick(); shot("14_providers"); back()
        text("النشر والملفات").performClick(); shot("15_publish"); back()
        text("الرؤى والمراجعة").performClick(); shot("16_insights")
        rule.onAllNodesWithText("الأداء").onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); shot("17_insights_performance"); back()
    }
}
