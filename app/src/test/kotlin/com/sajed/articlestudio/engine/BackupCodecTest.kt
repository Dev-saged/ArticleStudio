package com.sajed.articlestudio.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {
    @Test fun accountsAndShareSettingsRoundTripWithoutSecrets() {
        val b = BackupFile(savedAt = 5, accounts = listOf(AccountBackup("a1", "telegram", "قناتي", true, 3, 20, 8, 23, "", """{"chat":"@c"}""", 1)),
            shareGaps = mapOf("instagram" to 5), backfill = false)
        val txt = BackupManager.encode(b)
        assertFalse(txt.contains("tok") || txt.contains("cookie"))
        val d = BackupManager.decode(txt)
        assertEquals("قناتي", d.accounts.single().label); assertEquals(5, d.shareGaps["instagram"]); assertFalse(d.backfill)
    }

    @Test fun oldBackupsWithoutNewFieldsStillDecode() {
        val d = BackupManager.decode("""{"version":1,"savedAt":1,"sites":[],"reviews":[]}""")
        assertTrue(d.accounts.isEmpty() && d.shareGaps.isEmpty() && d.backfill)
    }
}
