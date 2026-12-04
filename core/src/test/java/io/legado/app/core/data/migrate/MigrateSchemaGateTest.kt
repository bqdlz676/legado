package io.legado.app.core.data.migrate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 数据清单 / 数据包版本迁移与兼容判定单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖派单七点：版本规范化比较、非法版本不抛带标记、高版本无链 Reject、有链 Migrate 且链序正确、
 * 迁移纯函数不改入参、包 minCore 高于内核 UpgradeCore、丢字段报告列名；另补一条同版本直读兜底。
 */
class MigrateSchemaGateTest {

    /** 恒等迁移函数：透传 Map，不补不丢，供自建多跳注册表造链。 */
    private val passThrough: MigrateFn = { input ->
        MigrationOutcome(LinkedHashMap(input), emptyList(), emptyList())
    }

    /** 自建两跳注册表：1.0 → 1.1 → 2.0，用于验链序；与内置 0→1 示例互不干扰。 */
    private fun twoHopMigrators(): Migrators {
        val v10 = SchemaVersion.parse("1.0")
        val v11 = SchemaVersion.parse("1.1")
        val v20 = SchemaVersion.parse("2.0")
        return Migrators(
            listOf(
                MigrationEntry(v10, v11, "1.0→1.1", passThrough),
                MigrationEntry(v11, v20, "1.1→2.0", passThrough),
            ),
        )
    }

    @Test
    fun `①版本串规范化比较 1．0 与 1．0．0 等值 短段补零`() {
        val a = SchemaVersion.parse("1.0")
        val b = SchemaVersion.parse("1.0.0")
        val integer = SchemaVersion.parse(1)

        assertTrue("1.0 应合法", a.valid)
        assertEquals("1.0 与 1.0.0 比较应为 0", 0, a.compareTo(b))
        assertEquals("1.0 与 1.0.0 应等值", a, b)
        assertEquals("整数 1 与 1.0.0 应等值", b, integer)
        assertTrue("2.0 应高于 1.9.9", SchemaVersion.parse("2.0") > SchemaVersion.parse("1.9.9"))
        assertTrue("1.0.0 应不低于 1.0", SchemaVersion.parse("1.0.0") >= a)
    }

    @Test
    fun `②非法版本串不抛异常 带回 invalid 标记`() {
        val dirty = listOf("", "   ", "abc", "1.x", "-1.0", "1..2", "1.0-alpha", null, true)
        for (raw in dirty) {
            val result = runCatching { SchemaVersion.parse(raw) }
            assertTrue("脏输入 $raw 不应抛异常", result.isSuccess)
            val version = result.getOrThrow()
            assertFalse("脏输入 $raw 应标记非法", version.valid)
            assertEquals("非法版本规范化串应为 invalid", "invalid", version.canonical)
        }
    }

    @Test
    fun `③数据 schema 高于内核且无迁移链 判 Reject`() {
        val gate = SchemaGate(Migrators.DEFAULT)
        val verdict = gate.judge(coreVersion = "1.0.0", dataSchema = "9.9.9", packMinCore = "")

        assertTrue("高版本无链应 Reject", verdict is CompatVerdict.Reject)
        val reject = verdict as CompatVerdict.Reject
        assertTrue("拒收原因应带双方版本", reject.reason.contains("9.9.9"))
    }

    @Test
    fun `④有迁移链 判 Migrate 且链序自低到高`() {
        val gate = SchemaGate(twoHopMigrators())
        val verdict = gate.judge(coreVersion = "1.0", dataSchema = "2.0", packMinCore = "")

        assertTrue("有链应 Migrate", verdict is CompatVerdict.Migrate)
        val chain = (verdict as CompatVerdict.Migrate).chain
        assertEquals("应为两跳", 2, chain.size)
        assertEquals("首跳起点 1.0", "1.0", chain[0].from.canonical)
        assertEquals("首跳到 1.1", "1.1", chain[0].to.canonical)
        assertEquals("次跳起点 1.1", "1.1", chain[1].from.canonical)
        assertEquals("次跳到 2.0", "2.0", chain[1].to.canonical)
    }

    @Test
    fun `⑤迁移是纯函数 入参 Map 字符串表示前后一致`() {
        val input = LinkedHashMap<String, Any?>(
            mapOf("entryCount" to 5, "legacyDomainLabel" to "旧标签位"),
        )
        val before = input.toString()

        val chain = Migrators.DEFAULT.chain(SchemaVersion.parse(0), SchemaVersion.parse(1))
        Migrators.DEFAULT.applyChain(input, chain)

        assertEquals("入参 Map 不得被迁移改写", before, input.toString())
    }

    @Test
    fun `⑥包 minCoreVersion 高于内核 判 UpgradeCore`() {
        val gate = SchemaGate(Migrators.DEFAULT)
        val verdict = gate.judge(coreVersion = "1.0", dataSchema = "1.0", packMinCore = "2.0")

        assertTrue("包要求内核更高应 UpgradeCore", verdict is CompatVerdict.UpgradeCore)
        val upgrade = verdict as CompatVerdict.UpgradeCore
        assertEquals("需升级到的版本为 2.0", "2.0", upgrade.need.canonical)
        assertEquals("本机内核版本为 1.0", "1.0", upgrade.have.canonical)
    }

    @Test
    fun `⑦迁移丢弃字段 报告逐字段列名 不静默`() {
        val input = linkedMapOf<String, Any?>(
            "entryCount" to 5,
            "legacyDomainLabel" to "旧标签位",
        )
        val chain = Migrators.DEFAULT.chain(SchemaVersion.parse(0), SchemaVersion.parse(1))
        val report = Migrators.DEFAULT.applyChain(input, chain)

        assertTrue("应发生丢弃", report.dropped)
        assertTrue("丢弃清单须列出被丢字段名", report.droppedFields.contains("legacyDomainLabel"))
        assertTrue("补缺域计数应进补字段清单", report.patchedFields.contains("domainCount"))
        val droppedEntry = report.steps.first().dropped.first()
        assertEquals("被丢字段名对齐", "legacyDomainLabel", droppedEntry.field)
        assertTrue("丢弃原因不得为空", droppedEntry.reason.isNotBlank())
    }

    @Test
    fun `兜底 数据 schema 不高于内核 直读 Compatible`() {
        val gate = SchemaGate(Migrators.DEFAULT)
        val verdict = gate.judge(coreVersion = "2.0", dataSchema = "1.0.0", packMinCore = "1")

        assertTrue("新内核读旧数据应 Compatible", verdict is CompatVerdict.Compatible)
    }
}
