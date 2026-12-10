package io.legado.app.core.text.layout.plateref

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 图版 ↔ 正文双向引用单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑪：未知 kind 归 OTHER 标 assumed、负页序不参与索引、空 plateId invalid、
 * spanLen ≤0 回落 1、charOffset <0 钳 0 标 clamped、绑定表按章节序稳定输出、
 * 悬空 ref 标 dangling 不丢、无引用图版标 orphanPlate、重复绑定标 duplicate、
 * jump 取最早引用 / 不存在标 miss 返 null、back 就近标 nearest / 全晚标 futureOnly 返最前、
 * 统计与输入一致。
 */
class PlateRefTest {

    // ① 未知 kind 判 invalid 归 OTHER 标 assumed
    @Test
    fun `① 未知种类归 OTHER 标 assumed 且 invalid`() {
        val plate = Plate.parse("atlas", "p-unknown", pageIndex = 2, caption = "疆域图")

        assertEquals(PlateKind.OTHER, plate.kind)
        assertTrue(plate.assumed)
        assertTrue(plate.invalid)
    }

    // ② pageIndex <0 判 invalid 不参与索引
    @Test
    fun `② 负页序图版 invalid 不入索引也不计孤儿`() {
        val bad = Plate.parse("MAP", "p-bad-page", pageIndex = -1)
        val ref = Ref.parse("p-bad-page", chapterIndex = 0, charOffset = 3, spanLen = 2)

        assertTrue(bad.invalid)
        val result = Bind.bind(listOf(ref), listOf(bad))

        assertTrue(result.orphanPlates.none { it.plateId == "p-bad-page" })
        assertEquals(1, result.bindings.size)
        assertTrue(result.bindings.first().dangling)
    }

    // ③ plateId 空判 invalid
    @Test
    fun `③ 空图版键判 invalid`() {
        val emptyId = Plate.parse("MAP", "", pageIndex = 0)

        assertTrue(emptyId.invalid)
        assertFalse(emptyId.assumed)
    }

    // ④ spanLen ≤0 判 invalid 回落 1
    @Test
    fun `④ 非正字数回落 1 且判 invalid`() {
        val zero = Ref.parse("p1", chapterIndex = 0, charOffset = 2, spanLen = 0)
        val neg = Ref.parse("p1", chapterIndex = 1, charOffset = 5, spanLen = -3)

        assertEquals(1, zero.spanLen)
        assertEquals(1, neg.spanLen)
        assertTrue(zero.invalid)
        assertTrue(neg.invalid)
        assertFalse(zero.clamped)
    }

    // ⑤ charOffset <0 判 invalid 钳 0 标 clamped
    @Test
    fun `⑤ 负偏移钳到 0 标 clamped 且 invalid`() {
        val ref = Ref.parse("p1", chapterIndex = 0, charOffset = -4, spanLen = 3)

        assertEquals(0, ref.charOffset)
        assertTrue(ref.clamped)
        assertTrue(ref.invalid)
    }

    // ⑥ 绑定表按章节序稳定输出
    @Test
    fun `⑥ 绑定表按章序再按偏移再按图版键升序`() {
        val plates = listOf(
            Plate.parse("MAP", "p1", pageIndex = 0),
            Plate.parse("TIMELINE", "p2", pageIndex = 1),
        )
        val refs = listOf(
            Ref.parse("p2", chapterIndex = 1, charOffset = 9, spanLen = 2),
            Ref.parse("p1", chapterIndex = 0, charOffset = 7, spanLen = 3),
            Ref.parse("p1", chapterIndex = 1, charOffset = 2, spanLen = 1),
            Ref.parse("p1", chapterIndex = 0, charOffset = 3, spanLen = 2),
        )

        val result = Bind.bind(refs, plates)

        assertEquals(
            listOf(0 to 3, 0 to 7, 1 to 2, 1 to 9),
            result.bindings.map { it.ref.chapterIndex to it.ref.charOffset },
        )
    }

    // ⑦ 悬空 ref 标 dangling 不被静默丢
    @Test
    fun `⑦ 指向缺失图版的引用标 dangling 仍留在表内`() {
        val plates = listOf(Plate.parse("MAP", "p1", pageIndex = 0))
        val refs = listOf(
            Ref.parse("p1", chapterIndex = 0, charOffset = 1, spanLen = 2),
            Ref.parse("ghost", chapterIndex = 2, charOffset = 5, spanLen = 1),
        )

        val result = Bind.bind(refs, plates)

        assertEquals(2, result.bindings.size)
        val ghost = result.bindings.first { it.ref.plateId == "ghost" }
        assertTrue(ghost.dangling)
        assertNull(ghost.plate)
    }

    // ⑧ 无引用图版标 orphanPlate
    @Test
    fun `⑧ 没有引用指向的图版列入孤儿清单`() {
        val plates = listOf(
            Plate.parse("MAP", "p-used", pageIndex = 0),
            Plate.parse("GENEALOGY", "p-orphan", pageIndex = 3),
        )
        val refs = listOf(Ref.parse("p-used", chapterIndex = 0, charOffset = 0, spanLen = 2))

        val result = Bind.bind(refs, plates)

        assertEquals(listOf("p-orphan"), result.orphanPlates.map { it.plateId })
    }

    // ⑨ 重复绑定标 duplicate
    @Test
    fun `⑨ 同一引用重复绑定同一图版第二次起标 duplicate`() {
        val plates = listOf(Plate.parse("MAP", "p1", pageIndex = 0))
        val first = Ref.parse("p1", chapterIndex = 0, charOffset = 4, spanLen = 2)
        val second = Ref.parse("p1", chapterIndex = 0, charOffset = 4, spanLen = 2)

        val result = Bind.bind(listOf(first, second), plates)

        assertFalse(result.bindings[0].duplicate)
        assertTrue(result.bindings[1].duplicate)
    }

    // ⑩ jump 取最早引用、缺失标 miss 返 null；back 就近标 nearest、全晚标 futureOnly
    @Test
    fun `⑩ 互跳取最早与最近，缺失返 null，全晚兜底最前`() {
        val plates = listOf(
            Plate.parse("MAP", "p1", pageIndex = 0),
            Plate.parse("TIMELINE", "p2", pageIndex = 1),
        )
        val refs = listOf(
            Ref.parse("p1", chapterIndex = 0, charOffset = 10, spanLen = 2),
            Ref.parse("p2", chapterIndex = 2, charOffset = 4, spanLen = 1),
            Ref.parse("p1", chapterIndex = 1, charOffset = 0, spanLen = 3),
        )
        val result = Bind.bind(refs, plates)

        // jump：p1 多条引用取章节序最前（ch0 off10）
        val early = requireNotNull(Jump.jump(result.bindings, "p1")) { "最早互跳应在场" }
        assertEquals("p1", early.plateId)
        assertEquals(0, early.chapterIndex)
        assertEquals(10, early.charOffset)

        // jump：plateId 不存在返 null（miss）
        assertNull(Jump.jump(result.bindings, "ghost"))

        // back：给定第 1 章，就近命中第 1 章 p1
        val nearest = requireNotNull(Jump.back(result.bindings, chapterIndex = 1, charOffset = 99)) { "就近回跳应在场" }
        assertTrue(nearest.nearest)
        assertFalse(nearest.futureOnly)
        assertEquals("p1", nearest.plateId)
        assertEquals(1, nearest.chapterIndex)

        // back：给定 -1 章，全部更晚 → futureOnly 返章节序最前一条
        val future = requireNotNull(Jump.back(result.bindings, chapterIndex = -1, charOffset = 0)) { "全晚兜底应在场" }
        assertTrue(future.futureOnly)
        assertFalse(future.nearest)
        assertEquals("p1", future.plateId)
        assertEquals(0, future.chapterIndex)
    }

    // ⑪ 统计与输入一致
    @Test
    fun `⑪ 统计口径与登记绑定互跳输入一致`() {
        val plates = listOf(
            Plate.parse("MAP", "p1", pageIndex = 0),
            Plate.parse("TIMELINE", "p2", pageIndex = 1),
            Plate.parse("atlas", "p3", pageIndex = 2),   // assumed + invalid
            Plate.parse("MAP", "", pageIndex = 0),        // 空键 invalid
        )
        val refs = listOf(
            Ref.parse("p1", chapterIndex = 0, charOffset = 10, spanLen = 2),
            Ref.parse("p1", chapterIndex = 2, charOffset = 4, spanLen = 2),
            Ref.parse("p1", chapterIndex = 0, charOffset = 10, spanLen = 2), // 重复
            Ref.parse("ghost", chapterIndex = 1, charOffset = 5, spanLen = 1), // 悬空
            Ref.parse("p1", chapterIndex = 1, charOffset = -1, spanLen = 3),   // clamped
        )

        val builder = PlateRefStatsBuilder()
        plates.forEach(builder::record)
        refs.forEach(builder::record)

        val result = Bind.bind(refs, plates)
        builder.recordBind(result)

        builder.recordJump(Jump.jump(result.bindings, "ghost") == null)
        val nearest = requireNotNull(Jump.back(result.bindings, chapterIndex = 1, charOffset = 99)) { "就近回跳应在场" }
        builder.recordBack(nearest.nearest, nearest.futureOnly)
        val future = requireNotNull(Jump.back(result.bindings, chapterIndex = -1, charOffset = 0)) { "全晚兜底应在场" }
        builder.recordBack(future.nearest, future.futureOnly)

        val stats = builder.build()

        assertEquals(4, stats.plateCount)
        assertEquals(5, stats.refCount)
        // invalid：坏图版 2（p3 assumed、空键）+ 坏引用 1（clamped）
        assertEquals(3, stats.invalidCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.danglingCount)
        assertEquals(1, stats.orphanPlateCount)
        assertEquals(1, stats.duplicateCount)
        assertEquals(1, stats.missCount)
        assertEquals(1, stats.nearestCount)
        assertEquals(1, stats.futureOnlyCount)
        assertEquals(1.25, stats.avgRefsPerPlate, 1e-9)
        assertEquals(4, stats.maxRefsPerPlate)
        assertEquals(1, stats.danglingPlateIdCount)
    }

    // 附：显式 OTHER 不算 assumed
    @Test
    fun `附 显式 OTHER 种类不标 assumed`() {
        val plate = Plate.parse("OTHER", "p-other", pageIndex = 0)

        assertFalse(plate.assumed)
        assertFalse(plate.invalid)
        assertEquals(PlateKind.OTHER, plate.kind)
    }

    // 附：空绑定表 back 返 null，不抛
    @Test
    fun `附 空绑定表互跳返 null`() {
        assertNull(Jump.jump(emptyList(), "p1"))
        assertNull(Jump.back(emptyList(), chapterIndex = 0, charOffset = 0))
    }
}
