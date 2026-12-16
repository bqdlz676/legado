package io.legado.app.help.credits

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 出处汇总模型守卫测试（纯 JVM，不引 Android）。
 *
 * 断言口径：
 * - 分组覆盖规格五域（人物 CBDB / 地名 CHGIS / 高程 SRTM / 古籍 ctext / 字典康熙字典）；
 * - 每条记录有来源名、许可口径与资产锚点，或落「来源待补」兜底行；
 * - 未知域 key 经兜底函数返回待补行，并回写未知 key 便于补录；
 * - 模型层声明名只含合规标识字符，不引用 Android。
 */
class DataCreditsGuardTest {

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    @Test
    fun `entries cover the five spec domains`() {
        assertEquals(5, DataCredits.entries.size)
        val domains = DataCredits.entries.map { it.domain }.toSet()
        assertTrue(domains.contains(CreditDomain.PERSON))
        assertTrue(domains.contains(CreditDomain.PLACE))
        assertTrue(domains.contains(CreditDomain.ELEVATION))
        assertTrue(domains.contains(CreditDomain.CLASSIC_TEXT))
        assertTrue(domains.contains(CreditDomain.DICT))
    }

    @Test
    fun `every entry carries source and asset or pending fallback`() {
        DataCredits.entries.forEach { entry ->
            assertTrue("来源名不得为空", entry.sourceName.isNotBlank())
            assertTrue("许可口径不得为空", entry.licenseNote.isNotBlank())
            assertTrue("资产路径不得为空", entry.assetPath.isNotBlank())
            if (entry.sourceName != DataCredits.PENDING_SOURCE) {
                assertTrue("已登记域应带本地资产锚点", entry.assetPath.isNotBlank())
            }
        }
    }

    @Test
    fun `unknown domain key falls back to pending row`() {
        val pending = DataCredits.entryForKey("NO_SUCH_DOMAIN")
        assertEquals(DataCredits.PENDING_SOURCE, pending.sourceName)
        assertTrue("待补注记应回写未知 key", pending.note.contains("NO_SUCH_DOMAIN"))
    }

    @Test
    fun `registered domain resolves to its own entry`() {
        CreditDomain.values().forEach { domain ->
            assertEquals(domain, DataCredits.entryFor(domain).domain)
        }
    }

    @Test
    fun `model source keeps plain identifiers and no android import`() {
        val source = File(sourceRoot, "io/legado/app/help/credits/DataCredits.kt").readText()
        assertFalse("模型层不得引用 Android", source.contains("android."))

        val forbidden = setOf('.', ':', ';', '[', ']', '/', '\\', '<', '>')
        Regex("""(?:fun|val|var)\s+([A-Za-z0-9_]+)""").findAll(source).forEach { match ->
            val name = match.groupValues[1]
            name.forEach { ch ->
                assertFalse("标识符 $name 含非法字符 $ch", forbidden.contains(ch))
            }
        }
    }
}
