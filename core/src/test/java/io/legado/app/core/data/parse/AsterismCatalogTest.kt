package io.legado.app.core.data.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AsterismCatalog] 星官目录单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：星官编号排序、成员按位次排序、星编号反查、引号内逗号不切列、
 * 列数不符坏行、必填空值跳过、链路标记 1 / 0 / 其他三态；另附两件真实 CSV 集成测。
 * 每条用例标注「改坏哪条解析规则会让它红」。
 */
class AsterismCatalogTest {

    /** 星官样本：两条，编号乱序，输出须按编号升序。 */
    private val asterismsSample = """
        code,name,parentGroup,source
        ziwei,紫微垣,三垣,《晋书·天文志》
        jiao,角宿,二十八宿,《步天歌》
    """.trimIndent()

    /** 成员样本：角宿两条位次乱序；引号内逗号保留在出处字段。 */
    private val membersSample = buildString {
        appendLine("asterismId,memberIndex,starId,linkToNext,source,confidence")
        appendLine("jiao,2,66040,0,《史记·天官书》,high")
        appendLine("jiao,1,65269,1,《史记·天官书》,high")
        appendLine("ziwei,1,1123,1,\"《步天歌》,紫微垣\",medium")
        appendLine("bad,1,,1,缺星编号应跳过,low")
    }

    /** 装配内联样本。 */
    private fun load(): AsterismCatalog = AsterismCatalog.fromText(asterismsSample, membersSample)

    /** 星官清单：按编号升序输出；parentGroup / source 附记带出。 */
    @Test
    fun `星官清单 按编号升序`() {
        val catalog = load()
        val codes = catalog.asterisms().map { it.code }
        assertEquals(listOf("jiao", "ziwei"), codes)
        val jiao = catalog.asterisms().first { it.code == "jiao" }
        assertEquals("角宿", jiao.name)
        assertEquals("二十八宿", jiao.parentGroup)
    }

    /** 成员排序：同星官按位次升序，位次缺失排末位。 */
    @Test
    fun `成员 按位次升序`() {
        val catalog = load()
        val members = catalog.membersOf("jiao")
        assertEquals(listOf("65269", "66040"), members.map { it.starId })
        assertEquals(true, members.first().linkToNext)
        assertEquals(false, members.last().linkToNext)
        assertTrue("未登记星官返空表", catalog.membersOf("nanshan").isEmpty())
    }

    /** 星编号反查：HIP 编号命中成员；未命中返回 null。 */
    @Test
    fun `星编号反查 命中返回成员`() {
        val catalog = load()
        val hit = catalog.starOf("65269")
        assertEquals("jiao", hit?.asterismId)
        assertEquals(1, hit?.memberIndex)
        assertNull("未登记编号返回 null", catalog.starOf("99999"))
    }

    /** 引号内逗号：不切列，出处字段完整保留逗号文本。 */
    @Test
    fun `CSV引号内逗号 不切列`() {
        val catalog = load()
        val ziweiSource = "《步天歌》,紫微垣"
        val member = catalog.membersOf("ziwei").single()
        assertEquals(ziweiSource, member.source)
        assertEquals("medium", member.confidence)
    }

    /** 必填空值：starId 空行进跳过统计，不进索引。 */
    @Test
    fun `必填空值 进跳过统计`() {
        val catalog = load()
        assertEquals("三条合法成员入册", 3, catalog.loaded["members"])
        assertEquals("一条缺星编号坏行", 1, catalog.skipped["members"])
        assertNull("坏行星编号不可查", catalog.starOf(""))
    }

    /** 链路标记三态：`1` → true，`0` → false，其余 → null。 */
    @Test
    fun `链路标记 三态解析`() {
        val text = buildString {
            appendLine("asterismId,memberIndex,starId,linkToNext,source,confidence")
            appendLine("a,1,1,1,s,high")
            appendLine("a,2,2,0,s,high")
            appendLine("a,3,3,x,s,low")
        }
        val catalog = AsterismCatalog.fromText(asterismsSample, text)
        val members = catalog.membersOf("a")
        assertEquals(true, members[0].linkToNext)
        assertEquals(false, members[1].linkToNext)
        assertNull("非 0/1 标记落 null", members[2].linkToNext)
    }

    /** 列数不符：行进坏行清单，不影响其余行。 */
    @Test
    fun `CSV列数不符 行进坏行`() {
        val text = buildString {
            appendLine("asterismId,memberIndex,starId,linkToNext,source,confidence")
            appendLine("a,1,1")
            appendLine("a,2,2,0,s,high")
        }
        val catalog = AsterismCatalog.fromText(asterismsSample, text)
        assertEquals(1, catalog.loaded["members"])
        assertEquals(1, catalog.skipped["members"])
    }

    /** null 文本降级：目录 / 成员皆空，查询返空表 / null。 */
    @Test
    fun `null文本 空目录降级`() {
        val empty = AsterismCatalog.fromText(null, null)
        assertTrue(empty.asterisms().isEmpty())
        assertTrue(empty.membersOf("jiao").isEmpty())
        assertNull(empty.starOf("65269"))
    }

    /** 集成测：两件真实 CSV 存在时行数达契约下限；缺件 skip。 */
    @Test
    fun `集成测 真实星官目录行数对账`() {
        val catalog = ParseTestAssets.readText("astro/asterisms.csv")
        val members = ParseTestAssets.readText("astro/asterism_members.csv")
        val allPresent = catalog != null && members != null
        if (allPresent) {
            val table = AsterismCatalog.fromText(catalog, members)
            assertTrue("星官表 ≥232，实际 ${table.loaded["asterisms"]}", table.loaded["asterisms"]!! >= 232)
            assertTrue("成员表 ≥768，实际 ${table.loaded["members"]}", table.loaded["members"]!! >= 768)
            assertTrue("真实星官清单非空", table.asterisms().isNotEmpty())
        } else {
            // null 文本降级：目录 / 成员皆空，查询返空表 / null（AsterismCatalog.kt:108-109,118,133；
            // 对照本类 `null文本 空目录降级`）。
            val empty = AsterismCatalog.fromText(null, null)
            assertTrue("缺件降级 星官清单返空表", empty.asterisms().isEmpty())
            assertTrue("缺件降级 成员检索返空表", empty.membersOf("jiao").isEmpty())
            assertNull("缺件降级 星编号反查返 null", empty.starOf("65269"))
        }
    }
}
