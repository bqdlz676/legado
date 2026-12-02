package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ProgressArbiter] 阅读进度多端冲突仲裁纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：时间新者胜、同刻比章下标、同章比位置、仍并列取来源字典序小者、
 * 落后超容差同章位置倒挂待裁决、更新者回退更早章节待裁决、越界 / 负位置 / 章下标越界 /
 * 时间戳非正 / 来源空白拒绝、空与单候选、全等重复、同输入幂等、交换入参确定性、状态机事件
 * 迁移。每条用例标注「改坏哪条生产规则会让它红」。
 */
class ProgressArbiterTest {

    /** 各章字符长度表夹具：四章各 1000 码元。 */
    private val lengths: List<Long> = listOf(1000L, 1000L, 1000L, 1000L)

    /** 夹具快捷构造快照；章下标 / 位置 / 时间戳 / 来源由调用方给出。 */
    private fun snap(
        chapter: Int,
        position: Long,
        timestamp: Long,
        source: String,
    ): ProgressSnapshot = ProgressSnapshot(
        chapterIndex = chapter,
        position = position,
        timestamp = timestamp,
        source = source,
    )

    /** 取已采纳分支；非该分支直接失败，避免断言落空到 null。 */
    private fun asAdopted(state: ProgressConflictState): ProgressConflictState.Adopted =
        when (state) {
            is ProgressConflictState.Adopted -> state
            else -> error("期望 Adopted，实际：${state::class.simpleName}")
        }

    /** 取待裁决分支；非该分支直接失败。 */
    private fun asPending(state: ProgressConflictState): ProgressConflictState.Pending =
        when (state) {
            is ProgressConflictState.Pending -> state
            else -> error("期望 Pending，实际：${state::class.simpleName}")
        }

    /** 取拒绝分支；非该分支直接失败。 */
    private fun asRejected(state: ProgressConflictState): ProgressConflictState.Rejected =
        when (state) {
            is ProgressConflictState.Rejected -> state
            else -> error("期望 Rejected，实际：${state::class.simpleName}")
        }

    // ---- 比较链主路径 ----

    /** 时间戳新者胜：改坏「晚的覆盖早的」主规则会让它红。 */
    @Test
    fun `newer timestamp wins`() {
        val newer = snap(chapter = 1, position = 100, timestamp = 2_000_000L, source = "device-a")
        val older = snap(chapter = 1, position = 100, timestamp = 1_000_000L, source = "device-b")

        val state = ProgressArbiter.arbitrate(newer, older, lengths)
        val adopted = asAdopted(state)
        assertEquals(newer, adopted.winner)
        assertEquals(AdoptReason.NEWER_TIMESTAMP, adopted.reason)
    }

    /** 同时间戳比章下标：下标大者胜；改坏平局第一级会让它红。 */
    @Test
    fun `same timestamp larger chapter wins`() {
        val laterChapter = snap(chapter = 3, position = 50, timestamp = 1_000_000L, source = "device-a")
        val earlierChapter = snap(chapter = 2, position = 900, timestamp = 1_000_000L, source = "device-b")

        val state = ProgressArbiter.arbitrate(laterChapter, earlierChapter, lengths)
        val adopted = asAdopted(state)
        assertEquals(laterChapter, adopted.winner)
        assertEquals(AdoptReason.LARGER_CHAPTER, adopted.reason)
    }

    /** 同刻同章比位置：位置大者胜；改坏平局第二级会让它红。 */
    @Test
    fun `same chapter larger position wins`() {
        val farther = snap(chapter = 1, position = 800, timestamp = 1_000_000L, source = "device-a")
        val nearer = snap(chapter = 1, position = 400, timestamp = 1_000_000L, source = "device-b")

        val state = ProgressArbiter.arbitrate(farther, nearer, lengths)
        val adopted = asAdopted(state)
        assertEquals(farther, adopted.winner)
        assertEquals(AdoptReason.LARGER_POSITION, adopted.reason)
    }

    /** 同刻同章同位置：取来源标识字典序小者；改坏平局末级或改成取大会让它红。 */
    @Test
    fun `still tied smaller source lexicographic wins`() {
        val sourceB = snap(chapter = 1, position = 300, timestamp = 1_000_000L, source = "device-b")
        val sourceA = snap(chapter = 1, position = 300, timestamp = 1_000_000L, source = "device-a")

        val state = ProgressArbiter.arbitrate(sourceB, sourceA, lengths)
        val adopted = asAdopted(state)
        assertEquals(sourceA, adopted.winner)
        assertEquals(AdoptReason.SOURCE_LEXICOGRAPHIC, adopted.reason)
    }

    /** 平局末级反向入参：字典序小者无论入参先后都胜；检验确定性不依赖入参顺序。 */
    @Test
    fun `source tiebreak order independent`() {
        val first = snap(chapter = 1, position = 300, timestamp = 1_000_000L, source = "device-a")
        val second = snap(chapter = 1, position = 300, timestamp = 1_000_000L, source = "device-b")

        assertEquals(first, asAdopted(ProgressArbiter.arbitrate(first, second, lengths)).winner)
        assertEquals(first, asAdopted(ProgressArbiter.arbitrate(second, first, lengths)).winner)
    }

    // ---- 待裁决分支 ----

    /** 落后超漂移容差、同章位置明显更靠后：悬置待裁决；改坏容差 / 步长判定会让它红。 */
    @Test
    fun `stale but farther same chapter pending`() {
        val newer = snap(chapter = 1, position = 100, timestamp = 500_000L, source = "device-a")
        val olderFarther = snap(chapter = 1, position = 600, timestamp = 100_000L, source = "device-b")

        val state = ProgressArbiter.arbitrate(newer, olderFarther, lengths)
        val pending = asPending(state)
        assertEquals(PendingReason.STALE_BUT_FARTHER, pending.reason)
        assertEquals(newer, pending.left)
        assertEquals(olderFarther, pending.right)
    }

    /** 更新者回到更早章节：回退待裁决，不静默采纳新端；改坏回退判定会让它红。 */
    @Test
    fun `rollback to earlier chapter pending`() {
        val newerBack = snap(chapter = 1, position = 100, timestamp = 500_000L, source = "device-a")
        val olderAhead = snap(chapter = 3, position = 50, timestamp = 100_000L, source = "device-b")

        val state = ProgressArbiter.arbitrate(newerBack, olderAhead, lengths)
        val pending = asPending(state)
        assertEquals(PendingReason.ROLLBACK_EARLIER_CHAPTER, pending.reason)
    }

    /** 落后未超容差、同章位置更远：仍按时间戳采纳新者，不悬置；改坏容差边界会让它红。 */
    @Test
    fun `stale within drift threshold adopts newer`() {
        val newer = snap(chapter = 1, position = 100, timestamp = 500_000L, source = "device-a")
        val olderFarther = snap(chapter = 1, position = 600, timestamp = 499_000L, source = "device-b")

        val state = ProgressArbiter.arbitrate(newer, olderFarther, lengths)
        val adopted = asAdopted(state)
        assertEquals(newer, adopted.winner)
        assertEquals(AdoptReason.NEWER_TIMESTAMP, adopted.reason)
    }

    /** 跨章大幅前向跳跃、时间戳接近：新者胜，属正常前进不待裁；改坏前向跳跃判定会让它红。 */
    @Test
    fun `large forward chapter jump within drift adopts newer`() {
        val newer = snap(chapter = 3, position = 200, timestamp = 500_000L, source = "device-a")
        val older = snap(chapter = 0, position = 10, timestamp = 499_000L, source = "device-b")

        val state = ProgressArbiter.arbitrate(newer, older, lengths)
        val adopted = asAdopted(state)
        assertEquals(newer, adopted.winner)
        assertEquals(AdoptReason.NEWER_TIMESTAMP, adopted.reason)
    }

    // ---- 拒绝分支 ----

    /** 章内位置 ≥ 章长：越界拒绝；改坏章长上界校验会让它红。 */
    @Test
    fun `position beyond chapter length rejected`() {
        val bad = snap(chapter = 0, position = 1_000L, timestamp = 1_000_000L, source = "device-a")
        val good = snap(chapter = 1, position = 100, timestamp = 1_000_000L, source = "device-b")

        val state = ProgressArbiter.arbitrate(bad, good, lengths)
        val rejected = asRejected(state)
        assertEquals(RejectReason.POSITION_OUT_OF_BOUNDS, rejected.reason)
        assertEquals(bad, rejected.snapshot)
    }

    /** 章内位置为负：越界拒绝；改坏负位置拦截会让它红。 */
    @Test
    fun `negative position rejected`() {
        val bad = snap(chapter = 0, position = -1L, timestamp = 1_000_000L, source = "device-a")

        val state = ProgressArbiter.arbitrate(bad, null, lengths)
        val rejected = asRejected(state)
        assertEquals(RejectReason.POSITION_OUT_OF_BOUNDS, rejected.reason)
    }

    /** 章下标超出章长表长度：拒绝；改坏章下标上界校验会让它红。 */
    @Test
    fun `chapter index beyond length table rejected`() {
        val bad = snap(chapter = 9, position = 100, timestamp = 1_000_000L, source = "device-a")

        val state = ProgressArbiter.arbitrate(bad, null, lengths)
        val rejected = asRejected(state)
        assertEquals(RejectReason.CHAPTER_INDEX_INVALID, rejected.reason)
    }

    /** 章下标为负：拒绝；改坏负下标拦截会让它红。 */
    @Test
    fun `negative chapter index rejected`() {
        val bad = snap(chapter = -1, position = 100, timestamp = 1_000_000L, source = "device-a")

        val state = ProgressArbiter.arbitrate(bad, null, lengths)
        val rejected = asRejected(state)
        assertEquals(RejectReason.CHAPTER_INDEX_INVALID, rejected.reason)
    }

    /** 时间戳为零：拒绝（零视为未取到时钟）；改坏零时间戳拦截会让它红。 */
    @Test
    fun `zero timestamp rejected`() {
        val bad = snap(chapter = 0, position = 100, timestamp = 0L, source = "device-a")

        val state = ProgressArbiter.arbitrate(bad, null, lengths)
        val rejected = asRejected(state)
        assertEquals(RejectReason.TIMESTAMP_INVALID, rejected.reason)
    }

    /** 时间戳为负：拒绝；改坏负时间戳拦截会让它红。 */
    @Test
    fun `negative timestamp rejected`() {
        val bad = snap(chapter = 0, position = 100, timestamp = -5L, source = "device-a")

        val state = ProgressArbiter.arbitrate(bad, null, lengths)
        val rejected = asRejected(state)
        assertEquals(RejectReason.TIMESTAMP_INVALID, rejected.reason)
    }

    /** 来源标识空白：来源未知拒绝；改坏来源空白拦截会让它红。 */
    @Test
    fun `blank source rejected`() {
        val bad = snap(chapter = 0, position = 100, timestamp = 1_000_000L, source = "")

        val state = ProgressArbiter.arbitrate(bad, null, lengths)
        val rejected = asRejected(state)
        assertEquals(RejectReason.SOURCE_UNKNOWN, rejected.reason)
    }

    /** 来源标识纯空白字符：同样来源未知拒绝。 */
    @Test
    fun `whitespace source rejected`() {
        val bad = snap(chapter = 0, position = 100, timestamp = 1_000_000L, source = "   ")

        val state = ProgressArbiter.arbitrate(bad, null, lengths)
        val rejected = asRejected(state)
        assertEquals(RejectReason.SOURCE_UNKNOWN, rejected.reason)
    }

    // ---- 空 / 单候选 / 全等 / 幂等 ----

    /** 两侧皆空：无冲突态；改坏空输入分支会让它红。 */
    @Test
    fun `both null candidates no conflict`() {
        val state = ProgressArbiter.arbitrate(null, null, lengths)
        assertTrue(state is ProgressConflictState.NoConflict)
    }

    /** 仅一份合法候选：单候选直接采纳；改坏单边分支会让它红。 */
    @Test
    fun `single candidate adopted`() {
        val only = snap(chapter = 2, position = 400, timestamp = 1_000_000L, source = "device-a")

        val state = ProgressArbiter.arbitrate(only, null, lengths)
        val adopted = asAdopted(state)
        assertEquals(only, adopted.winner)
        assertEquals(AdoptReason.SINGLE_CANDIDATE, adopted.reason)
    }

    /** 两份快照四字段全等：判全等重复，保留首份；改坏全等去重会让它红。 */
    @Test
    fun `identical duplicate adopted`() {
        val first = snap(chapter = 1, position = 300, timestamp = 1_000_000L, source = "device-a")
        val second = snap(chapter = 1, position = 300, timestamp = 1_000_000L, source = "device-a")

        val state = ProgressArbiter.arbitrate(first, second, lengths)
        val adopted = asAdopted(state)
        assertEquals(AdoptReason.IDENTICAL_DUPLICATE, adopted.reason)
        assertEquals(first, adopted.winner)
    }

    /** 同输入连裁两次结果逐位一致：幂等；引入可变状态 / 随机会让它红。 */
    @Test
    fun `arbitration idempotent`() {
        val a = snap(chapter = 2, position = 120, timestamp = 1_000_000L, source = "device-a")
        val b = snap(chapter = 1, position = 800, timestamp = 900_000L, source = "device-b")

        val first = ProgressArbiter.arbitrate(a, b, lengths)
        val second = ProgressArbiter.arbitrate(a, b, lengths)
        assertEquals(first, second)
    }

    /** 交换双候选入参：胜者与理由一致；比较链不依赖入参顺序。 */
    @Test
    fun `swapped arguments same winner and reason`() {
        val a = snap(chapter = 2, position = 120, timestamp = 1_000_000L, source = "device-a")
        val b = snap(chapter = 1, position = 800, timestamp = 900_000L, source = "device-b")

        val leftFirst = asAdopted(ProgressArbiter.arbitrate(a, b, lengths))
        val rightFirst = asAdopted(ProgressArbiter.arbitrate(b, a, lengths))
        assertEquals(leftFirst.winner, rightFirst.winner)
        assertEquals(leftFirst.reason, rightFirst.reason)
    }

    // ---- 状态机事件 ----

    /** 事件入口：Offer 单候选 → 采纳；Compare 双候选 → 比较链；Clear 复位无冲突。 */
    @Test
    fun `event offer compare and clear transition`() {
        val only = snap(chapter = 0, position = 60, timestamp = 1_000_000L, source = "device-a")
        val offered = ProgressArbiter.reduce(
            ProgressArbiter.initial(),
            ProgressConflictEvent.Offer(only),
            lengths,
        )
        assertEquals(only, asAdopted(offered).winner)

        val a = snap(chapter = 1, position = 100, timestamp = 1_000_000L, source = "device-a")
        val b = snap(chapter = 1, position = 200, timestamp = 1_000_000L, source = "device-b")
        val compared = ProgressArbiter.reduce(offered, ProgressConflictEvent.Compare(a, b), lengths)
        assertEquals(b, asAdopted(compared).winner)

        val cleared = ProgressArbiter.reduce(compared, ProgressConflictEvent.Clear)
        assertTrue(cleared is ProgressConflictState.NoConflict)
    }

    /** 章长表缺省：只拦负位置，不判章长越界；缺表场景下靠前位置可采纳。 */
    @Test
    fun `missing length table skips bound check`() {
        val loose = snap(chapter = 7, position = 5_000L, timestamp = 1_000_000L, source = "device-a")

        val state = ProgressArbiter.arbitrate(loose, null, null)
        val adopted = asAdopted(state)
        assertEquals(loose, adopted.winner)
        assertFalse(adopted.winner.position < 0L)
    }
}
