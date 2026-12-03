package io.legado.app.core.compute

import io.legado.app.core.compute.ChapterSplitContract.ChapterEntry
import io.legado.app.core.compute.ChapterSplitContract.FallbackMode
import io.legado.app.core.compute.ChapterSplitContract.MergeSide
import io.legado.app.core.compute.ChapterSplitContract.ChapterDecision.MergeInto
import io.legado.app.core.compute.ChapterSplitContract.ChapterDecision.Keep
import io.legado.app.core.compute.ChapterSplitContract.ChapterDecision.SplitAt
import io.legado.app.core.compute.ChapterSplitContract.ChapterDecision.Unresolvable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ChapterSplitContract] 章节切分与归并决策单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：卷标题永不合并 / 切分；残章并入最近合规锚点章；超长章切点
 * 只落段落边界并留试切点回退记录；残缺输入落 [Unresolvable]，禁 null 兜底、禁静默丢章。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class ChapterSplitContractTest {

    /** 夹具快捷构造：默认正文 500 字、层级 0、无段落边界。 */
    private fun entry(
        title: String = "第一章",
        bodyLength: Int = 500,
        level: Int = 0,
        offsets: List<Int> = emptyList(),
    ): ChapterEntry = ChapterEntry(
        title = title,
        bodyLength = bodyLength,
        level = level,
        paragraphOffsets = offsets,
    )

    @Test
    fun `正常长度章保留为独立章`() {
        // 红点：长度合规章被误判合并或切分，分支类型断言会红。
        val result = ChapterSplitContract.decide(listOf(entry(bodyLength = 500)))
        assertTrue(result.single() is Keep)
    }

    @Test
    fun `超短章优先并入前一章`() {
        // 红点：残章被保留，或并入方向 / 目标下标判反，side 与 targetIndex 断言会红。
        val result = ChapterSplitContract.decide(
            listOf(entry(title = "正文章", bodyLength = 500), entry(title = "残章", bodyLength = 12)),
        )
        val merged = result[1] as MergeInto
        assertEquals(MergeSide.Predecessor, merged.side)
        assertEquals(0, merged.targetIndex)
        assertTrue(merged.reason.contains("超短章"))
    }

    @Test
    fun `连续超短章整体并入同一前锚点章`() {
        // 红点：残章链互相并入成环，或后两个残章找不到锚点被误保留，目标下标断言会红。
        val result = ChapterSplitContract.decide(
            listOf(
                entry(title = "正文章", bodyLength = 500),
                entry(title = "残章一", bodyLength = 10),
                entry(title = "残章二", bodyLength = 15),
                entry(title = "残章三", bodyLength = 8),
            ),
        )
        assertEquals(Keep::class, result[0]::class)
        for (i in 1..3) {
            val merged = result[i] as MergeInto
            assertEquals(MergeSide.Predecessor, merged.side)
            assertEquals(0, merged.targetIndex)
        }
    }

    @Test
    fun `超长章按段落边界切分并记录试切点回退`() {
        // 红点：切点落到句中、回退方向判反、probes 与 offsets 脱节，落点 / fallback 断言会红。
        val result = ChapterSplitContract.decide(
            listOf(entry(bodyLength = 12000, offsets = listOf(3000, 6000, 9000))),
        )
        val split = result.single() as SplitAt
        assertEquals(listOf(3000, 9000), split.offsets)
        assertEquals(2, split.probes.size)
        assertEquals(FallbackMode.NearestBefore, split.probes[0].fallback)
        assertEquals(FallbackMode.NearestAfter, split.probes[1].fallback)
        assertTrue(split.probes[0].fallbackReason.isNotBlank())
        assertTrue(split.reason.contains("切为 3 段"))
    }

    @Test
    fun `卷标题骨架章保留不参与合并`() {
        // 红点：卷标题被并入相邻章，或被当作超长章切分，分支类型断言会红。
        val result = ChapterSplitContract.decide(
            listOf(
                entry(title = "卷一", bodyLength = 0, level = 1),
                entry(title = "残章", bodyLength = 12),
                entry(title = "正文章", bodyLength = 500),
            ),
        )
        assertTrue(result[0] is Keep)
        val merged = result[1] as MergeInto
        assertEquals(MergeSide.Successor, merged.side)
        assertEquals(2, merged.targetIndex)
    }

    @Test
    fun `空标题残章并入相邻章`() {
        // 红点：空标题残章被误保留，或被当成超长章切分，分支类型断言会红。
        val result = ChapterSplitContract.decide(
            listOf(entry(title = "正文章", bodyLength = 500), entry(title = "   ", bodyLength = 10)),
        )
        val merged = result[1] as MergeInto
        assertEquals(MergeSide.Predecessor, merged.side)
        assertEquals(0, merged.targetIndex)
        assertTrue(merged.reason.contains("空标题残章"))
    }

    @Test
    fun `空目录返回无法解析不猜默认章`() {
        // 红点：空目录被兜底成空决策列表或首章保留，分支类型断言会红。
        val result = ChapterSplitContract.decide(emptyList())
        assertTrue(result.single() is Unresolvable)
    }

    @Test
    fun `单章正常章独立保留`() {
        // 红点：单章被强行并入不存在的相邻章，分支类型断言会红。
        val result = ChapterSplitContract.decide(listOf(entry(bodyLength = 420)))
        assertTrue(result.single() is Keep)
    }

    @Test
    fun `全书全超短无锚点逐章保留待人工合并`() {
        // 红点：残章链互相并入成环，或静默吞掉某一章，分支类型与章数断言会红。
        val result = ChapterSplitContract.decide(
            listOf(entry(title = "残章一", bodyLength = 12), entry(title = "残章二", bodyLength = 18)),
        )
        assertEquals(2, result.size)
        assertTrue(result.all { it is Keep })
        assertTrue((result[0] as Keep).reason.contains("残章"))
    }

    @Test
    fun `超长章无段落边界回退为无法解析禁止句中切`() {
        // 红点：无边界超长章被在句中硬切，或静默保留为普通章，分支类型断言会红。
        val result = ChapterSplitContract.decide(
            listOf(entry(bodyLength = 9000, offsets = emptyList())),
        )
        val unresolvable = result.single() as Unresolvable
        assertTrue(unresolvable.reason.contains("段落边界"))
    }

    @Test
    fun `负正文长度返回无法解析`() {
        // 红点：非法长度被兜底成 0 长度正常章，分支类型断言会红。
        val result = ChapterSplitContract.decide(listOf(entry(bodyLength = -5)))
        assertTrue(result.single() is Unresolvable)
    }

    @Test
    fun `切点直接命中段落边界记 OnBoundary 无回退`() {
        // 红点：命中边界被误记为前后回退，fallback 模式断言会红。
        val result = ChapterSplitContract.decide(
            listOf(entry(bodyLength = 12000, offsets = listOf(4000, 8000))),
        )
        val split = result.single() as SplitAt
        assertEquals(listOf(4000, 8000), split.offsets)
        assertTrue(split.probes.all { it.fallback == FallbackMode.OnBoundary })
    }

    @Test
    fun `空标题但正文非残章保留待补标题不并入`() {
        // 红点：有正文的空标题章被吞进相邻章，分支类型断言会红。
        val result = ChapterSplitContract.decide(
            listOf(entry(title = "   ", bodyLength = 600)),
        )
        val kept = result.single() as Keep
        assertTrue(kept.reason.contains("补标题"))
    }

    @Test
    fun `负层级返回无法解析`() {
        // 红点：非法层级被兜底成正文章处理，分支类型断言会红。
        val result = ChapterSplitContract.decide(listOf(entry(bodyLength = 500, level = -1)))
        assertTrue(result.single() is Unresolvable)
    }
}
