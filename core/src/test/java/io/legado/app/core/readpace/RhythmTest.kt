package io.legado.app.core.readpace.rhythm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读节奏切分 / 合并纯函数单测（只用 org.junit，禁 kotlin.test）。
 *
 * 覆盖：空输入、负时刻留痕、连续成段、超阈值断段、换书断段、阈值钳制、同日多段合并、
 * 跨日不合并、字数汇总、日键公历换算、段序号、activeMs 不含间隙、负字数钳 0。
 * 时刻由入参固定，不读系统钟、不引时钟库。
 */
class RhythmTestLegacy {

    private val dayMs = RhythmKernel.DAY_MS
    private val plusEight = 8L * 3_600L

    /** 由本地墙钟时刻反推纪元毫秒；测试内固定算术，不引时钟库。 */
    private fun epoch(dayIndex: Long, hour: Int, minute: Int, second: Int = 0): Long =
        dayIndex * dayMs + hour * 3_600_000L + minute * 60_000L + second * 1_000L - plusEight * 1_000L

    private fun mark(id: String, book: String, atMs: Long, words: Long = 100L) =
        RhythmMark(markId = id, bookId = book, atMs = atMs, words = words)

    /** 取成功分支；非 Built 直接失败。 */
    private fun asBuilt(outcome: RhythmKernel.RhythmResult): RhythmKernel.RhythmResult.Built =
        when (outcome) {
            is RhythmKernel.RhythmResult.Built -> outcome
            else -> error("期望 Built 分支，实际：${outcome::class.simpleName}")
        }

    @Test
    fun `空输入返回空结果`() {
        val outcome = RhythmKernel.analyze(emptyList())
        assertTrue(outcome is RhythmKernel.RhythmResult.Empty)
    }

    @Test
    fun `负时刻剔除并留痕其余成段`() {
        val outcome = asBuilt(
            RhythmKernel.analyze(
                listOf(
                    mark("bad", "b", -1L),
                    mark("ok", "b", epoch(0, 10, 0)),
                )
            )
        )
        assertEquals(1, outcome.segments.size)
        assertTrue(outcome.traces.any { it.reason == RhythmKernel.REASON_NEGATIVE_TIMESTAMP })
    }

    @Test
    fun `连续同书短间隙并入同一段`() {
        val outcome = asBuilt(
            RhythmKernel.analyze(
                listOf(
                    mark("m1", "b", epoch(0, 10, 0)),
                    mark("m2", "b", epoch(0, 10, 1)),
                )
            )
        )
        assertEquals(1, outcome.segments.size)
        assertEquals(2, outcome.segments.first().markCount)
        assertEquals(60_000L, outcome.segments.first().activeMs)
    }

    @Test
    fun `超阈值间隔断成两段`() {
        val outcome = asBuilt(
            RhythmKernel.analyze(
                listOf(
                    mark("m1", "b", epoch(0, 10, 0)),
                    mark("m2", "b", epoch(0, 11, 0)),
                )
            )
        )
        assertEquals(2, outcome.segments.size)
    }

    @Test
    fun `换书必断段`() {
        val outcome = asBuilt(
            RhythmKernel.analyze(
                listOf(
                    mark("m1", "bookA", epoch(0, 10, 0)),
                    mark("m2", "bookB", epoch(0, 10, 1)),
                )
            )
        )
        assertEquals(2, outcome.segments.size)
        assertEquals("bookA", outcome.segments[0].bookId)
        assertEquals("bookB", outcome.segments[1].bookId)
    }

    @Test
    fun `间隔阈值越界先钳制并留痕`() {
        val outcome = asBuilt(
            RhythmKernel.analyze(
                listOf(
                    mark("m1", "b", epoch(0, 10, 0, 0)),
                    mark("m2", "b", epoch(0, 10, 0, 20)),
                ),
                gapThresholdMs = 0L,
            )
        )
        assertEquals(1, outcome.segments.size)
        assertTrue(outcome.traces.any { it.reason == RhythmKernel.REASON_GAP_CLAMPED })
    }

    @Test
    fun `同日同书多段合并为一个日块`() {
        val outcome = asBuilt(
            RhythmKernel.analyze(
                listOf(
                    mark("m1", "b", epoch(0, 10, 0), 100),
                    mark("m2", "b", epoch(0, 10, 1), 100),
                    mark("m3", "b", epoch(0, 11, 0), 200),
                    mark("m4", "b", epoch(0, 11, 1), 200),
                )
            )
        )
        assertEquals(2, outcome.segments.size)
        assertEquals(1, outcome.blocks.size)
        assertEquals(2, outcome.blocks.first().segmentCount)
        assertTrue(outcome.traces.any { it.reason == RhythmKernel.REASON_MERGED_SAME_DAY })
    }

    @Test
    fun `跨日两段不合并`() {
        val outcome = asBuilt(
            RhythmKernel.analyze(
                listOf(
                    mark("m1", "b", epoch(0, 10, 0)),
                    mark("m2", "b", epoch(0, 10, 1)),
                    mark("m3", "b", epoch(1, 10, 0)),
                    mark("m4", "b", epoch(1, 10, 1)),
                )
            )
        )
        assertEquals(2, outcome.blocks.size)
        assertEquals("1970-01-01", outcome.blocks[0].dayKey)
        assertEquals("1970-01-02", outcome.blocks[1].dayKey)
    }

    @Test
    fun `日块字数为各段汇总`() {
        val outcome = asBuilt(
            RhythmKernel.analyze(
                listOf(
                    mark("m1", "b", epoch(0, 10, 0), 100),
                    mark("m2", "b", epoch(0, 10, 1), 100),
                    mark("m3", "b", epoch(0, 11, 0), 200),
                    mark("m4", "b", epoch(0, 11, 1), 200),
                )
            )
        )
        assertEquals(600L, outcome.blocks.first().wordCount)
    }

    @Test
    fun `日键换算纪元首日与次日`() {
        assertEquals("1970-01-01", RhythmKernel.dayKeyOf(0))
        assertEquals("1970-01-02", RhythmKernel.dayKeyOf(1))
    }

    @Test
    fun `段序号按时刻从零递增`() {
        val outcome = asBuilt(
            RhythmKernel.analyze(
                listOf(
                    mark("m1", "b", epoch(0, 10, 0)),
                    mark("m2", "b", epoch(0, 11, 0)),
                )
            )
        )
        assertEquals(0, outcome.segments[0].segmentSeq)
        assertEquals(1, outcome.segments[1].segmentSeq)
    }

    @Test
    fun `日块 activeMs 只计段内跨度不含段间间隙`() {
        val outcome = asBuilt(
            RhythmKernel.analyze(
                listOf(
                    mark("m1", "b", epoch(0, 10, 0)),
                    mark("m2", "b", epoch(0, 10, 1)),
                    mark("m3", "b", epoch(0, 11, 0)),
                    mark("m4", "b", epoch(0, 11, 1)),
                )
            )
        )
        // 两段各 60000ms；段间 59 分钟间隙不计入 activeMs。
        assertEquals(120_000L, outcome.blocks.first().activeMs)
    }

    @Test
    fun `负字数在汇总时钳为零`() {
        val outcome = asBuilt(
            RhythmKernel.analyze(
                listOf(
                    mark("m1", "b", epoch(0, 10, 0), -5),
                    mark("m2", "b", epoch(0, 10, 1), 100),
                )
            )
        )
        assertEquals(100L, outcome.segments.first().wordCount)
    }
}
