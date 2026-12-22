package io.legado.app.help.license

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * KNOW-LICENSE-01 台账守卫：三域逐表在册、星表署名链接可点、PD / 自有无外链、许可不明拦截上线。
 */
class CreditsLedgerTest {

    @Test
    fun `三域逐表许可在册且字段非空`() {
        assertEquals(3, CreditsLedger.entries.size)
        CreditsLedger.entries.forEach { e ->
            assertTrue("来源名不得为空", e.sourceName.isNotBlank())
            assertTrue("表名不得为空", e.table.isNotBlank())
            assertTrue("资产锚点不得为空", e.assetPath.isNotBlank())
            assertTrue("许可标识不得为空", e.licenseId.isNotBlank())
        }
    }

    @Test
    fun `星表 CC BY-SA 署名链接可点`() {
        val astro = CreditsLedger.entryFor(LicenseDomain.ASTRO)!!
        assertEquals(CreditsLedger.LICENSE_CC_BY_SA_40, astro.licenseId)
        val link = CreditsLedger.linkFor(astro)
        assertTrue(link != null)
        assertTrue(link!!.url.startsWith("https://"))
        assertEquals(CreditsLedger.URL_CC_BY_SA_40, link.url)
    }

    @Test
    fun `地图 PD 与自有合成表无可点外链`() {
        val map = CreditsLedger.entryFor(LicenseDomain.MAP)!!
        val zhCi = CreditsLedger.entryFor(LicenseDomain.ZH_CI)!!
        assertEquals(CreditsLedger.LICENSE_PD, map.licenseId)
        assertEquals(CreditsLedger.LICENSE_OWN_PUBLIC, zhCi.licenseId)
        assertNull(CreditsLedger.linkFor(map))
        assertNull(CreditsLedger.linkFor(zhCi))
    }

    @Test
    fun `许可不明条目不可上线`() {
        val unknown = LicenseEntry(
            domain = LicenseDomain.ASTRO,
            table = "x",
            sourceName = "待核来源",
            licenseId = "",
            licenseName = "许可待核",
            licenseUrl = null,
            assetPath = "assets/x",
            offlineOk = false,
            note = "门禁样例",
        )
        assertFalse(CreditsLedger.canPublish(unknown))
        CreditsLedger.entries.forEach { assertTrue(CreditsLedger.canPublish(it)) }
    }
}
