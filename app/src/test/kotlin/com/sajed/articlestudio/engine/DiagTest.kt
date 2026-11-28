package com.sajed.articlestudio.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sajed.articlestudio.data.GitHubSettings
import com.sajed.articlestudio.data.SecretStore
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DiagTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val mem = HashMap<String, String>()
    private val secrets = object : SecretStore(ctx) {
        override fun put(name: String, value: String) { if (value.isEmpty()) mem.remove(name) else mem[name] = value }
        override fun get(name: String) = mem[name].orEmpty()
        override fun has(name: String) = mem.containsKey(name)
    }

    @Test fun scrubRemovesTokensKeysAndPasswords() {
        val raw = "token=ghp_ABCDEFGHIJKLMNOPQRSTUVWXYZ012345 key: AIzaSyA1234567890abcdefghijklmnopqrstu Bearer abc.def.ghijklmnop password=hunter2xyz bot 123456789:AAHdqTcvCH1vGWJxfSeofSAs0K5PALDsawQ x"
        val s = DiagRules.scrub(raw)
        listOf("ghp_ABC", "AIzaSy", "abc.def.ghij", "hunter2", "AAHdqTcv").forEach { assertFalse("$it leaked: $s", s.contains(it)) }
        assertTrue(s.contains("Bearer ***") && s.contains("password=***"))
        assertEquals("زر Post غير موجود", DiagRules.scrub("زر Post غير موجود"))
    }

    @Test fun titleKeepsErrorAndFirstAppFrame() {
        val st = "java.lang.IllegalStateException: boom\n\tat androidx.compose.Foo.bar(Foo.kt:1)\n\tat com.sajed.articlestudio.ui.pipe.Home.x(Home.kt:42)\n"
        val t = DiagRules.titleOf(st)
        assertTrue(t.startsWith("java.lang.IllegalStateException: boom") && t.contains("Home.kt:42"))
    }

    @Test fun crashesAreRecordedShownOnceAndScrubbed() {
        val d = DiagReporter(ctx, GitHubSettings(ctx, secrets), GitHubClient(OkHttpClient(), GitHubSettings(ctx, secrets)))
        d.writeCrash(RuntimeException("failed with token=ghp_ABCDEFGHIJKLMNOPQRSTUVWXYZ012345"), "main", 1_000)
        assertEquals(1, d.crashes.value.size)
        assertFalse(d.crashes.value[0].text.contains("ghp_ABC"))
        assertTrue(d.pending >= 1)
        d.acknowledge()
        assertTrue(d.crashes.value.isEmpty())
        d.writeCrash(IllegalStateException("again"), "main", 2_000_000)
        assertEquals(1, d.crashes.value.size)
    }

    @Test fun shareFailuresQueueLocallyAndFlushIsNoopWithoutToken() = runBlocking {
        val d = DiagReporter(ctx, GitHubSettings(ctx, secrets), GitHubClient(OkHttpClient(), GitHubSettings(ctx, secrets)))
        val before = d.pending
        d.recordShare("linkedin", "ui_changed", "لم أجد زر النشر", """{"buttons":["Post"],"url":"https://www.linkedin.com/feed/"}""", "عنوان", 5_000)
        assertEquals(before + 1, d.pending)
        assertEquals(0, d.flush())
        assertEquals(before + 1, d.pending)
    }
}
