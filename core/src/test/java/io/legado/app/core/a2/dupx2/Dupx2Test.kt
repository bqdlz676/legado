package io.legado.app.core.a2.dupx2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * dupx2 三件（Kernel / Model / Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：归一撞名键建组；组内多来源判跨源；大小写与空白噪声
 * 归一后撞名；分组与方案按输入稳定顺序；撞占用集追加 ` (n)`；空名出局为 invalid；
 * 统计画像逐趟对账。
 */
class Dupx2Test {

    /** 正例：同名同来源两本归为一组，跨源标记为 false。 */
    @Test
    fun sameNameSameSourceGroupsTogether() {
        val outcome = Dupx2Kernel.group(
            listOf(
                DupEntry("1", "红楼梦", "cn1"),
                DupEntry("2", "红楼梦", "cn1"),
            ),
        )
        assertEquals(1, outcome.groups.size)
        assertEquals(2, outcome.groups.first().entries.size)
        assertFalse(outcome.groups.first().crossSource)
        assertTrue(outcome.singletons.isEmpty())
    }

    /** 正例：同名不同来源归为一组，跨源标记为 true。 */
    @Test
    fun sameNameCrossSourceFlagged() {
        val outcome = Dupx2Kernel.group(
            listOf(
                DupEntry("1", "红楼梦", "cn1"),
                DupEntry("2", "红楼梦", "cn2"),
            ),
        )
        assertEquals(1, outcome.groups.size)
        assertTrue(outcome.groups.first().crossSource)
    }

    /** 正例：不同书名不撞名，全部落单本清单。 */
    @Test
    fun differentNamesAreSingletons() {
        val outcome = Dupx2Kernel.group(
            listOf(
                DupEntry("1", "呐喊", "x"),
                DupEntry("2", "边城", "x"),
            ),
        )
        assertTrue(outcome.groups.isEmpty())
        assertEquals(2, outcome.singletons.size)
    }

    /** 正例：大小写差异不影响撞名判定。 */
    @Test
    fun caseInsensitiveCollisionGroups() {
        val outcome = Dupx2Kernel.group(
            listOf(
                DupEntry("1", "Dream", "x"),
                DupEntry("2", "dream", "x"),
            ),
        )
        assertEquals(1, outcome.groups.size)
        assertEquals("dream", outcome.groups.first().key)
    }

    /** 正例：分组按键首次出现顺序稳定排列，不按键名重排。 */
    @Test
    fun groupOrderStableByFirstAppearance() {
        val outcome = Dupx2Kernel.group(
            listOf(
                DupEntry("1", "b", "x"),
                DupEntry("2", "a", "x"),
                DupEntry("3", "b", "x"),
            ),
        )
        assertEquals(listOf("b", "a"), outcome.groups.map { it.key })
    }

    /** 正例：主名未被占用，避让结果即主名本身。 */
    @Test
    fun resolveFreeNameReturnsBase() {
        assertEquals("novel", Dupx2Kernel.resolve("novel", emptySet()))
    }

    /** 边界：主名撞占用集，首避让序号为 (1)。 */
    @Test
    fun resolveCollisionGetsOne() {
        assertEquals("novel (1)", Dupx2Kernel.resolve("novel", setOf("novel")))
    }

    /** 边界：(1) 也被占用时，序号递增到 (2)。 */
    @Test
    fun resolveSecondCollisionGetsTwo() {
        assertEquals(
            "novel (2)",
            Dupx2Kernel.resolve("novel", setOf("novel", "novel (1)")),
        )
    }

    /** 正例：消歧方案按输入稳定顺序排出，编号次序不乱。 */
    @Test
    fun planOutputKeepsInputOrder() {
        val plans = Dupx2Kernel.plan(
            listOf(
                DupEntry("e1", "a", "x"),
                DupEntry("e2", "b", "x"),
                DupEntry("e3", "a", "x"),
            ),
        )
        assertEquals(listOf("e1", "e2", "e3"), plans.map { it.id })
        assertEquals("a", plans[0].finalName)
        assertEquals("b", plans[1].finalName)
        assertEquals("a (1)", plans[2].finalName)
        assertEquals(1, plans[2].suffix)
    }

    /** 边界：首尾与内部连续空白归一后视为同键。 */
    @Test
    fun whitespaceFlattenedToSameKey() {
        assertEquals(
            Dupx2Kernel.foldKey("  Hong  Kong "),
            Dupx2Kernel.foldKey("Hong Kong"),
        )
    }

    /** 边界：来源归一后为空，计入 ASSUMED 推定条目。 */
    @Test
    fun blankSourceCountedAssumed() {
        val entries = listOf(DupEntry("1", "边城", ""))
        assertEquals(1, Dupx2Kernel.countAssumed(entries))
    }

    /** 边界：外部占用集同样参与大小写不敏感避让。 */
    @Test
    fun externalOccupiedBlocksBaseName() {
        assertEquals("taken (1)", Dupx2Kernel.resolve("taken", setOf("taken")))
    }

    /** 边界：占用集里的 `(1)` 大小写混写，避让序号仍递增到 (2)。 */
    @Test
    fun caseInsensitiveOccupiedSkipsOne() {
        assertEquals(
            "novel (2)",
            Dupx2Kernel.resolve("novel", setOf("Novel (1)")),
        )
    }

    /** 非法：展示名归一后为空，出局为 invalid，不进任何组。 */
    @Test
    fun blankNameIsInvalid() {
        val outcome = Dupx2Kernel.group(listOf(DupEntry("1", "  ", "x")))
        assertEquals(1, outcome.invalid.size)
        assertTrue(outcome.groups.isEmpty())
        assertTrue(outcome.singletons.isEmpty())
    }

    /** 画像：累加器逐趟累计条目、组、副本、非法、推定与方案数，快照只读对账。 */
    @Test
    fun statsRecorderAccumulatesMarks() {
        val outcome = Dupx2Kernel.group(
            listOf(
                DupEntry("1", "红楼梦", "cn1"),
                DupEntry("2", "红楼梦", "cn1"),
                DupEntry("3", "边城", ""),
                DupEntry("4", "  ", "x"),
            ),
        )
        val recorder = Dupx2Stats2Recorder()
        recorder.record(outcome)
        val snap = recorder.snapshot()
        assertEquals(4, snap.entryCount)
        assertEquals(1, snap.groupCount)
        assertEquals(2, snap.duplicateCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(0, snap.renamedCount)
        assertEquals(Dupx2Stats2.Empty, Dupx2Stats2.Empty)
    }
}
