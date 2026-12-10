package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DataLoadPort] 契约单测（纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住数据装载端口的类别隔离、行序列口径与枚举类别契约；
 * 不锁生产实现。断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class DataLoadPortTest {

    /** 内存桩：类别 → 行表 + 调用类别记录；不接触资产供给件。 */
    private class FakeDataPort : DataLoadPort {
        val registry = LinkedHashMap<DataRowKind, MutableList<DataRow>>()
        val requested = mutableListOf<DataRowKind>()

        override fun load(kind: DataRowKind): Sequence<DataRow> {
            requested += kind
            return registry[kind].orEmpty().asSequence()
        }
    }

    private fun row(vararg pairs: Pair<String, String>): DataRow =
        DataRow(fields = mapOf(*pairs))

    // ---- 正常口径 ----

    @Test
    fun `load returns rows for registered kind`() {
        val port = FakeDataPort()
        port.registry[DataRowKind.PERSON] = mutableListOf(row("id" to "p1", "canonical" to "孔子"))
        assertEquals(1, port.load(DataRowKind.PERSON).count())
    }

    @Test
    fun `sequence preserves registration order`() {
        val port = FakeDataPort()
        port.registry[DataRowKind.GEO_PLACE] = mutableListOf(
            row("地名" to "第一"),
            row("地名" to "第二"),
            row("地名" to "第三"),
        )
        val names = port.load(DataRowKind.GEO_PLACE).map { it.field("地名") }.toList()
        assertEquals(listOf("第一", "第二", "第三"), names)
    }

    @Test
    fun `row field lookup returns value`() {
        val port = FakeDataPort()
        port.registry[DataRowKind.MEASURE] = mutableListOf(row("name" to "尺", "value_in_base" to "0.33"))
        val row = port.load(DataRowKind.MEASURE).first()
        assertEquals("尺", row.field("name"))
        assertEquals("0.33", row.field("value_in_base"))
    }

    @Test
    fun `row size matches field count`() {
        val row = row("a" to "1", "b" to "2", "c" to "3")
        assertEquals(3, row.size)
    }

    @Test
    fun `two kinds keep isolated rows`() {
        val port = FakeDataPort()
        port.registry[DataRowKind.ALLUSION] = mutableListOf(row("词目" to "典故甲"))
        port.registry[DataRowKind.CURRENCY] = mutableListOf(row("name" to "铜钱"), row("name" to "布帛"))
        assertEquals(1, port.load(DataRowKind.ALLUSION).count())
        assertEquals(2, port.load(DataRowKind.CURRENCY).count())
    }

    // ---- 边界口径 ----

    @Test
    fun `unknown kind returns empty sequence`() {
        val port = FakeDataPort()
        assertTrue(port.load(DataRowKind.STAR).count() == 0)
    }

    @Test
    fun `load never returns null`() {
        val port = FakeDataPort()
        assertNotNull(port.load(DataRowKind.ERA))
    }

    @Test
    fun `missing field returns null`() {
        val port = FakeDataPort()
        port.registry[DataRowKind.PERSON] = mutableListOf(row("id" to "p1"))
        assertNull(port.load(DataRowKind.PERSON).first().field("canonical"))
    }

    @Test
    fun `empty registered kind yields empty sequence`() {
        val port = FakeDataPort()
        port.registry[DataRowKind.DICT_CHAR] = mutableListOf()
        assertEquals(0, port.load(DataRowKind.DICT_CHAR).count())
    }

    @Test
    fun `sequence iteration does not throw on bad row`() {
        val port = FakeDataPort()
        port.registry[DataRowKind.CALENDAR] = mutableListOf(row("date" to "x"))
        var threw = false
        try {
            port.load(DataRowKind.CALENDAR).toList()
        } catch (e: Throwable) {
            threw = true
        }
        assertFalse(threw)
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `load takes enum kind not string`() {
        val port = FakeDataPort()
        port.load(DataRowKind.ASTERISM)
        // 契约：入参是枚举常量，类别口不许拼字符串。
        assertEquals(1, port.requested.size)
        assertTrue(port.requested.first() is DataRowKind)
    }

    @Test
    fun `enum pins exactly seventeen classes`() {
        assertEquals(17, DataRowKind.entries.size)
    }

    @Test
    fun `row fields are string to string`() {
        val row = row("k" to "v")
        val entry = row.fields.entries.first()
        assertTrue(entry.key is String)
        assertTrue(entry.value is String)
    }

    @Test
    fun `load result is a sequence of data rows`() {
        val port = FakeDataPort()
        port.registry[DataRowKind.DICT_USAGE] = mutableListOf(row("字" to "山"))
        val seq = port.load(DataRowKind.DICT_USAGE)
        assertTrue(seq is Sequence<DataRow>)
        assertTrue(seq.first() is DataRow)
    }

    @Test
    fun `kind argument is first and only parameter`() {
        val port = FakeDataPort()
        port.load(DataRowKind.GEO_ROUTE)
        // 契约：load 入参只有类别，不带路径 / 版本 / 偏移量。
        assertEquals(DataRowKind.GEO_ROUTE, port.requested.first())
    }
}
