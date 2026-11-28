package com.sajed.articlestudio.engine

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BloggerDatesTest {
    @Test fun parsesBloggerTimestamps() {
        assertEquals(1764331200000L, bloggerTime("2025-11-28T12:00:00+00:00"))
        assertEquals(0L, bloggerTime("غير صالح")); assertEquals(0L, bloggerTime(null))
    }

    @Test fun publishedOfReadsPostByPathAndTreats404AsUnknown() = runBlocking {
        val s = MockWebServer(); s.start()
        s.enqueue(MockResponse().setBody("""{"id":"77","name":"مدونة"}"""))
        s.enqueue(MockResponse().setBody("""{"published":"2026-11-20T10:00:00+02:00"}"""))
        s.enqueue(MockResponse().setResponseCode(404).setBody("{}"))
        s.enqueue(MockResponse().setResponseCode(500).setBody("{}"))
        val p = GooglePublisher(OkHttpClient(), { "t" }, "https://b.example", s.url("").toString().trimEnd('/'))
        assertEquals(1795161600000L, p.publishedOf("https://b.example/2026/11/a.html"))
        s.takeRequest(); assertTrue(s.takeRequest().path!!.contains("bypath?path=%2F2026%2F11%2Fa.html"))
        assertEquals(0L, p.publishedOf("https://b.example/2026/11/b.html"))
        assertEquals(null, p.publishedOf("https://b.example/2026/11/c.html"))
        s.shutdown()
    }
}
