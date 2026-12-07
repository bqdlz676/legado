package io.legado.app.core.syncmigrate

import io.legado.app.core.syncmigrate.losscheck.FieldKind
import io.legado.app.core.syncmigrate.losscheck.FieldSpec
import io.legado.app.core.syncmigrate.losscheck.LossChecker
import io.legado.app.core.syncmigrate.losscheck.LossIssue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * losscheck 单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 * 覆盖：规格构造校验、类型口径匹配、必填缺失检出、可选缺席不阻断、类型不符检出与实际类型名、
 * 分组计数分计、不可迁移清单汇总、干净快照放行、空规格空回执。
 */
class LossCheckTest {

    private fun spec(field: String, group: String, kind: FieldKind, required: Boolean = true) =
        FieldSpec(field, group, kind, required)

    // ---- 规格构造 ----

    @Test
    fun `规格空白字段名构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            spec("  ", "g1", FieldKind.String)
        }
    }

    @Test
    fun `规格空白分组构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            spec("reader.a", " ", FieldKind.String)
        }
    }

    // ---- 类型口径 ----

    @Test
    fun `各类型口径命中与落空`() {
        assertTrue(FieldKind.Bool.matches(true))
        assertTrue(FieldKind.Int.matches(3))
        assertTrue(FieldKind.Long.matches(3L))
        assertTrue(FieldKind.String.matches("s"))
        assertTrue(FieldKind.List.matches(listOf(1)))
        assertTrue(FieldKind.Map.matches(mapOf("k" to 1)))
        assertTrue(FieldKind.Any.matches("anything"))
        assertFalse(FieldKind.Int.matches("3"))
        assertFalse(FieldKind.String.matches(3))
        assertFalse(FieldKind.Bool.matches(null))
        assertEquals("null", FieldKind.Any.actualName(null))
        assertEquals("String", FieldKind.Any.actualName("s"))
    }

    // ---- 缺失检测 ----

    @Test
    fun `必填缺席记缺失并进不可迁移清单`() {
        val specs = listOf(spec("reader.a", "base", FieldKind.String))
        val report = LossChecker.check(specs, emptyMap())
        assertEquals(1, report.issueCount())
        assertTrue(report.issues.first() is LossIssue.MissingRequired)
        assertTrue(report.blocksMigration())
        assertEquals("reader.a", report.nonMigratable.first())
    }

    @Test
    fun `必填显式 null 同样记缺失`() {
        val specs = listOf(spec("reader.a", "base", FieldKind.String))
        val report = LossChecker.check(specs, mapOf("reader.a" to null))
        assertEquals(1, report.issueCount())
        assertTrue(report.issues.first() is LossIssue.MissingRequired)
    }

    @Test
    fun `可选字段缺席不记问题不阻断`() {
        val specs = listOf(spec("reader.opt", "base", FieldKind.String, required = false))
        val report = LossChecker.check(specs, emptyMap())
        assertTrue(report.issues.isEmpty())
        assertFalse(report.blocksMigration())
        assertTrue(report.nonMigratable.isEmpty())
    }

    // ---- 类型不符 ----

    @Test
    fun `在场但类型不符记不符并留实际类型名`() {
        val specs = listOf(spec("reader.a", "base", FieldKind.Int))
        val report = LossChecker.check(specs, mapOf("reader.a" to "not-int"))
        assertEquals(1, report.issueCount())
        val issue = report.issues.first() as LossIssue.TypeMismatch
        assertEquals(FieldKind.Int, issue.expected)
        assertEquals("String", issue.actual)
        assertTrue(report.blocksMigration())
    }

    @Test
    fun `可选字段在场类型不符仍算硬伤`() {
        val specs = listOf(spec("reader.opt", "base", FieldKind.Bool, required = false))
        val report = LossChecker.check(specs, mapOf("reader.opt" to 1))
        assertEquals(1, report.issueCount())
        assertTrue(report.nonMigratable.contains("reader.opt"))
    }

    // ---- 分组计数 ----

    @Test
    fun `分组计数缺失与不符分开计按首次出现序`() {
        val specs = listOf(
            spec("reader.a", "base", FieldKind.String),
            spec("reader.b", "base", FieldKind.Int),
            spec("sync.c", "cloud", FieldKind.Bool),
        )
        val snapshot = mapOf("reader.b" to "x", "sync.c" to "yes")
        val report = LossChecker.check(specs, snapshot)
        assertEquals(3, report.issueCount())
        assertEquals(2, report.byGroup.size)
        val base = report.byGroup.first { it.group == "base" }
        assertEquals(1, base.missing)
        assertEquals(1, base.mismatch)
        assertEquals(2, base.total())
        val cloud = report.byGroup.first { it.group == "cloud" }
        assertEquals(0, cloud.missing)
        assertEquals(1, cloud.mismatch)
    }

    @Test
    fun `不可迁移清单含缺失与不符字段`() {
        val specs = listOf(
            spec("reader.a", "base", FieldKind.String),
            spec("reader.b", "base", FieldKind.Int),
        )
        val report = LossChecker.check(specs, mapOf("reader.b" to "x"))
        assertEquals(2, report.nonMigratable.size)
        assertTrue(report.nonMigratable.contains("reader.a"))
        assertTrue(report.nonMigratable.contains("reader.b"))
    }

    // ---- 干净与空态 ----

    @Test
    fun `干净快照无问题放行`() {
        val specs = listOf(
            spec("reader.a", "base", FieldKind.String),
            spec("reader.b", "base", FieldKind.Int, required = false),
        )
        val report = LossChecker.check(specs, mapOf("reader.a" to "ok", "reader.b" to 7))
        assertTrue(report.issues.isEmpty())
        assertFalse(report.blocksMigration())
        assertTrue(report.byGroup.all { it.total() == 0 })
    }

    @Test
    fun `空规格出空回执`() {
        val report = LossChecker.check(emptyList(), mapOf("a" to 1))
        assertTrue(report.issues.isEmpty())
        assertTrue(report.byGroup.isEmpty())
        assertTrue(report.nonMigratable.isEmpty())
        assertFalse(report.blocksMigration())
    }
}
