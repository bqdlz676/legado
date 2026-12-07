package io.legado.app.core.syncmigrate

import io.legado.app.core.syncmigrate.fieldmap.FieldMapEntry
import io.legado.app.core.syncmigrate.fieldmap.FieldMapTable
import io.legado.app.core.syncmigrate.fieldmap.FieldMapper
import io.legado.app.core.syncmigrate.fieldmap.SynonymPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * fieldmap 单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 * 覆盖：条目构造校验、映射表查重与查表、主字段优先取值、同义词候补、空值视同缺席、
 * 未知字段原样保留、已被消费的同义词不再进保留表、回执计数一致性。
 */
class FieldMapTest {

    private fun entry(old: String, new: String, synonyms: List<String> = emptyList()) =
        FieldMapEntry(old, new, synonyms)

    // ---- 条目构造校验 ----

    @Test
    fun `条目空白旧字段构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) { entry("  ", "reader.a") }
    }

    @Test
    fun `条目空白新字段构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) { entry("reader.a", " ") }
    }

    @Test
    fun `条目旧新字段相同构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) { entry("reader.a", "reader.a") }
    }

    @Test
    fun `同义词空白构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            entry("old.a", "new.a", listOf("  "))
        }
    }

    @Test
    fun `同义词重复构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            entry("old.a", "new.a", listOf("old.a2", "old.a2"))
        }
    }

    @Test
    fun `同义词与主字段重名构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            entry("old.a", "new.a", listOf("old.a"))
        }
    }

    // ---- 映射表 ----

    @Test
    fun `映射表旧字段重复构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            FieldMapTable(listOf(entry("old.a", "new.a"), entry("old.a", "new.b")))
        }
    }

    @Test
    fun `查表命中未收录返 null 空表可用`() {
        val table = FieldMapTable(listOf(entry("old.a", "new.a")))
        assertEquals("new.a", table.newFieldOf("old.a"))
        assertEquals("old.a", table.entryOf("old.a")?.oldField)
        assertNull(table.newFieldOf("old.missing"))
        assertEquals(1, table.size())
        assertTrue(FieldMapTable.Empty.entries.isEmpty())
    }

    // ---- 取值优先序 ----

    @Test
    fun `主字段在场时主字段优先不走同义词`() {
        val candidates = SynonymPriority.candidates(
            oldField = "old.a",
            synonyms = listOf("old.a2"),
            snapshot = mapOf("old.a" to "v1", "old.a2" to "v2"),
        )
        val picked = SynonymPriority.pick(candidates)
        assertEquals("old.a", picked?.sourceField)
        assertEquals("v1", picked?.value)
    }

    @Test
    fun `主字段缺席时按声明序取第一个同义词`() {
        val candidates = SynonymPriority.candidates(
            oldField = "old.a",
            synonyms = listOf("old.a2", "old.a3"),
            snapshot = mapOf("old.a2" to null, "old.a3" to "v3"),
        )
        val picked = SynonymPriority.pick(candidates)
        assertEquals("old.a3", picked?.sourceField)
        assertEquals("v3", picked?.value)
    }

    @Test
    fun `全部缺席取值返 null`() {
        val picked = SynonymPriority.pick(emptyList())
        assertNull(picked)
    }

    // ---- 映射编排 ----

    @Test
    fun `主字段命中映射留痕不走同义词`() {
        val table = FieldMapTable(listOf(entry("old.a", "new.a", listOf("old.a2"))))
        val report = FieldMapper.map(table, mapOf("old.a" to "v1"))
        assertEquals("v1", report.mapped.getValue("new.a"))
        assertEquals(1, report.mappedSize())
        val trace = report.traces.first()
        assertEquals("new.a", trace.newField)
        assertEquals("old.a", trace.sourceField)
        assertFalse(trace.viaSynonym)
    }

    @Test
    fun `同义词候补命中留痕标记走同义词`() {
        val table = FieldMapTable(listOf(entry("old.a", "new.a", listOf("old.a2"))))
        val report = FieldMapper.map(table, mapOf("old.a2" to "v2"))
        assertEquals("v2", report.mapped.getValue("new.a"))
        val trace = report.traces.first()
        assertEquals("old.a2", trace.sourceField)
        assertTrue(trace.viaSynonym)
    }

    @Test
    fun `未收录旧字段原样保留不丢`() {
        val table = FieldMapTable(listOf(entry("old.a", "new.a")))
        val report = FieldMapper.map(table, mapOf("old.a" to "v1", "old.unknown" to "x"))
        assertEquals("x", report.retainedUnknown.getValue("old.unknown"))
        assertEquals(1, report.retainedSize())
    }

    @Test
    fun `已被消费的同义词不再进保留表`() {
        val table = FieldMapTable(listOf(entry("old.a", "new.a", listOf("old.a2"))))
        val report = FieldMapper.map(table, mapOf("old.a2" to "v2", "old.other" to "o"))
        assertFalse(report.retainedUnknown.containsKey("old.a2"))
        assertTrue(report.retainedUnknown.containsKey("old.other"))
    }

    @Test
    fun `主字段显式 null 视同缺席可由同义词顶上`() {
        val table = FieldMapTable(listOf(entry("old.a", "new.a", listOf("old.a2"))))
        val report = FieldMapper.map(table, mapOf("old.a" to null, "old.a2" to "v2"))
        assertEquals("v2", report.mapped.getValue("new.a"))
        assertTrue(report.traces.first().viaSynonym)
    }

    @Test
    fun `全部缺席时映射为空旧快照全保留`() {
        val table = FieldMapTable(listOf(entry("old.a", "new.a", listOf("old.a2"))))
        val report = FieldMapper.map(table, mapOf("old.other" to "o"))
        assertTrue(report.mapped.isEmpty())
        assertTrue(report.traces.isEmpty())
        assertEquals("o", report.retainedUnknown.getValue("old.other"))
    }

    @Test
    fun `空映射表全部旧字段保留`() {
        val report = FieldMapper.map(FieldMapTable.Empty, mapOf("a" to 1, "b" to 2))
        assertTrue(report.mapped.isEmpty())
        assertEquals(2, report.retainedSize())
        assertEquals(2, report.retainedUnknown.size)
    }
}
