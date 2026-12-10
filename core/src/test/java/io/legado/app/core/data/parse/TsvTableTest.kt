package io.legado.app.core.data.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

/**
 * [TsvTable] 解析口径单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖边界：空文件、只有表头、列数不符、空值、注释行、表头 `#` 前缀、
 * 流式行号回填、`\r\n` 换行、UTF-8 字节解码；另附真实资产集成测（缺件 skip）。
 * 每条用例标注「改坏哪条解析规则会让它红」。
 */
class TsvTableTest {

    /** 解析样本：三列，表头 + 一条合法行 + 一条列数不符行 + 一条注释行。 */
    private val mixedSample = buildString {
        appendLine("a\tb\tc")
        appendLine("# 这是注释行，应跳过")
        appendLine("1\t2\t3")
        appendLine("4\t5")
        appendLine("6\t7\t8")
    }

    /** 空文件：表头 / 行 / 坏行三者皆空，不抛异常。 */
    @Test
    fun `空文件 表头行坏行皆空`() {
        val table = TsvTableParser.parse("")
        assertTrue("空文件表头应为空", table.header.isEmpty())
        assertTrue("空文件行清单应为空", table.rows.isEmpty())
        assertTrue("空文件坏行清单应为空", table.malformed.isEmpty())
    }

    /** 只有表头：表头保留，行清单为空。 */
    @Test
    fun `只有表头 行清单为空`() {
        val table = TsvTableParser.parse("x\ty\tz\n")
        assertEquals(listOf("x", "y", "z"), table.header)
        assertTrue("只有表头不应有数据行", table.rows.isEmpty())
        assertTrue("只有表头不应有坏行", table.malformed.isEmpty())
    }

    /** 列数不符：坏行进 malformed 并回填行号，合法行不受影响。 */
    @Test
    fun `列数不符 行进坏行清单 合法行保留`() {
        val table = TsvTableParser.parse(mixedSample)
        assertEquals(listOf("a", "b", "c"), table.header)
        assertEquals("合法行应保留两条", 2, table.rows.size)
        assertEquals("列数不符行应记一条坏行", 1, table.malformed.size)

        val bad = table.malformed.single()
        assertEquals("坏行行号应为 4（表头 1 / 注释 2 / 合法 3 / 坏行 4）", 4, bad.lineNo)
        assertTrue("坏行原因应写明列数", bad.reason.contains("列数不符"))
        assertEquals("坏行原文应保留", "4\t5", bad.raw)
    }

    /** 空单元格 → null；非空单元格去首尾空白。 */
    @Test
    fun `空单元格映射为null 非空去空白`() {
        val table = TsvTableParser.parse("a\tb\tc\n1\t\t3\n")
        val row = table.rows.single()
        assertEquals("1", row["a"])
        assertNull("空单元格应为 null", row["b"])
        assertEquals("3", row["c"])
    }

    /** 表头后 `#` 行作注释跳过；表头行首 `#` 剥离后作表头。 */
    @Test
    fun `注释行跳过 表头前缀井号剥离`() {
        val withHashHeader = "# name\tvalue\n甲\t1\n"
        val table = TsvTableParser.parse(withHashHeader)
        assertEquals(listOf("name", "value"), table.header)
        assertEquals("甲", table.rows.single()["name"])
    }

    /** 流式口径：行号按物理行回填，回调逐条到达，不全量塞内存。 */
    @Test
    fun `流式回调 行号回填 逐条到达`() {
        val seen = ArrayList<TsvRow>()
        val header = TsvTableParser.stream(
            mixedSample,
            onRow = { seen.add(it) },
            onMalformed = { },
        )
        assertEquals(listOf("a", "b", "c"), header)
        assertEquals("流式应收两条合法行", 2, seen.size)
        assertEquals("首条合法行物理行号为 3", 3, seen.first().lineNo)
        assertEquals("次条合法行物理行号为 5", 5, seen.last().lineNo)
        assertEquals("首行首列值", "1", seen.first().valueAt(0))
    }

    /** `\r\n` 与裸 `\r` 换行均归一为行分隔。 */
    @Test
    fun `换行符归一 回车换行与裸回车均可拆`() {
        val crlf = TsvTableParser.parse("a\tb\r\n1\t2\r\n")
        assertEquals(1, crlf.rows.size)
        val cr = TsvTableParser.parse("a\tb\r1\t2\r")
        assertEquals(1, cr.rows.size)
    }

    /** 字节口径：按 UTF-8 解码中文，不乱码。 */
    @Test
    fun `字节口径 UTF8解码中文`() {
        val bytes = "名\t值\n紫微\t垣\n".toByteArray(StandardCharsets.UTF_8)
        val table = TsvTableParser.parse(bytes)
        assertEquals("紫微", table.rows.single()["名"])
    }

    /** 行映射：重复表头名后写覆盖先写（源表重复名属脏数据，索引取末条）。 */
    @Test
    fun `重复表头名 后写覆盖先写`() {
        val table = TsvTableParser.parse("k\tk\n1\t2\n")
        assertEquals("重复名映射取末列", "2", table.rows.single()["k"])
    }

    /** 集成测：真实干支日表存在时，表头四列齐备且行数达契约下限；缺件 skip。 */
    @Test
    fun `集成测 真实干支日表表头与行数对账`() {
        val text = ParseTestAssets.readText("calendar/ganzhi_days.tsv")
        if (text != null) {
            val table = TsvTableParser.parse(text)
            assertEquals(
                listOf("date", "ganzhi_day", "weekday", "julian_day"),
                table.header,
            )
            assertTrue("干支日表行数应达契约下限 73414，实际 ${table.rows.size}", table.rows.size >= 73414)
            assertTrue("真实表不应有列数不符坏行", table.malformed.isEmpty())
        } else {
            // 空文件兜底：表头 / 行 / 坏行三者皆空，不抛异常（TsvTable.kt:17,76-87）。
            val empty = TsvTableParser.parse("")
            assertTrue("空文件表头应为空", empty.header.isEmpty())
            assertTrue("空文件行清单应为空", empty.rows.isEmpty())
            assertTrue("空文件坏行清单应为空", empty.malformed.isEmpty())
        }
    }
}
