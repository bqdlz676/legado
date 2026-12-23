package io.legado.app.core.text.layout.navstack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读导航栈单测：压栈 / 后退 / 前进 / 统计。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。每条用例标注「改坏哪条规则会让它红」。
 */
class NavStackTest {

    private fun stop(
        chapter: Int,
        page: Int = 0,
        offset: Int = 0,
        kind: NavKind = NavKind.TOC,
    ): Stop = Stop.of(chapter, page, offset, kind)

    /** ① 未知 kind 归 LINK 并标 assumed：来源不可信但位置仍可用。 */
    @Test
    fun `unknown kind falls back to LINK marked assumed`() {
        val s = Stop.of(3, 1, 2, "UNKNOWN")

        assertEquals(NavKind.LINK, s.kind)
        assertTrue(s.assumed)
        assertFalse(s.invalid)
    }

    /** ② chapterIndex <0 判 invalid：负章序是占位，push 跳过不入栈。 */
    @Test
    fun `negative chapterIndex is invalid and skipped by push`() {
        val stats = NavStackStats()
        val back = mutableListOf<Stop>()
        val forward = mutableListOf<Stop>()
        val result = Push.push(back, forward, Stop.of(-1, 0, 0, NavKind.TOC), stats = stats)

        assertTrue(result.invalid)
        assertEquals(0, back.size)
        assertEquals(1, stats.snapshot().invalidCount)
    }

    /** ③ charOffset <0 钳 0 并标 clamped：偏移不可信，章页保留。 */
    @Test
    fun `negative charOffset clamps to zero marked clamped`() {
        val s = Stop.of(2, 1, -7, NavKind.SEARCH)

        assertEquals(0, s.charOffset)
        assertTrue(s.clamped)
    }

    /** ④ push 压入 back 并清空 forward：新跳转使旧前进路径全部失效。 */
    @Test
    fun `push appends to back and clears forward`() {
        val back = mutableListOf<Stop>()
        val forward = mutableListOf<Stop>()
        Push.push(back, forward, stop(0, 0, 0))
        Push.push(back, forward, stop(1, 0, 0))
        // 一次后退把当前点留在 forward，制造非空前进栈。
        Back.back(back, forward, stop(2, 0, 0))
        assertTrue(forward.isNotEmpty())

        val result = Push.push(back, forward, stop(3, 0, 0))

        assertTrue(result.pushed)
        assertEquals(listOf(stop(0, 0, 0), stop(3, 0, 0)), back)
        assertTrue(forward.isEmpty())
    }

    /** ⑤ 超 cap 丢最旧一条标 trimmed：栈不许无界增长。 */
    @Test
    fun `over cap evicts oldest marked trimmed`() {
        val stats = NavStackStats()
        val back = mutableListOf<Stop>()
        val forward = mutableListOf<Stop>()
        val first = stop(0, 0, 0)
        Push.push(back, forward, first, cap = 2, stats = stats)
        Push.push(back, forward, stop(1, 0, 0), cap = 2, stats = stats)
        val third = stop(2, 0, 0)
        val result = Push.push(back, forward, third, cap = 2, stats = stats)

        assertEquals(2, back.size)
        assertEquals(listOf(first), result.trimmed)
        assertEquals(stop(1, 0, 0), back.first())
        val snap = stats.snapshot()
        assertEquals(1, snap.trimmedCount)
        assertEquals(1, snap.trimmedOldestCount)
    }

    /** ⑥ 与栈顶相同标 dupPush 不压：重复点不留双份历史。 */
    @Test
    fun `same as stack top is dupPush not appended`() {
        val stats = NavStackStats()
        val back = mutableListOf<Stop>()
        val forward = mutableListOf<Stop>()
        val s = stop(4, 2, 9)

        Push.push(back, forward, s, stats = stats)
        val result = Push.push(back, forward, s, stats = stats)

        assertTrue(result.dupPush)
        assertFalse(result.pushed)
        assertEquals(1, back.size)
        assertEquals(1, stats.snapshot().dupPushCount)
    }

    /** ⑦ cap ≤0 回落 50 标 assumed：容量不可信，给安全默认上限。 */
    @Test
    fun `nonpositive cap falls back to fifty marked assumed`() {
        val stats = NavStackStats()
        val back = mutableListOf<Stop>()
        val forward = mutableListOf<Stop>()

        val result = Push.push(back, forward, stop(0), cap = 0, stats = stats)

        assertEquals(50, result.effectiveCap)
        assertTrue(result.assumed)
        assertTrue(result.pushed)
        assertTrue(stats.snapshot().assumedCount >= 1)
    }

    /** ⑧ 后退：空栈标 emptyStack 返 null；非空弹出并压 current 到 forward 标 popped；目标同 current 标 selfLoop。 */
    @Test
    fun `back empty returns null, nonempty pops and pushes current, selfLoop when equal`() {
        // 空栈：返 null，不伪造位置。
        val emptyBack = mutableListOf<Stop>()
        val emptyForward = mutableListOf<Stop>()
        val emptyStats = NavStackStats()
        val emptyResult = Back.back(emptyBack, emptyForward, stop(9), stats = emptyStats)

        assertNull(emptyResult.target)
        assertTrue(emptyResult.emptyStack)
        assertEquals(1, emptyStats.snapshot().emptyStackCount)

        // 非空：弹出栈顶，current 入 forward，标 popped。
        val back = mutableListOf<Stop>()
        val forward = mutableListOf<Stop>()
        val stats = NavStackStats()
        val a = stop(1, 0, 0)
        val b = stop(2, 0, 0)
        Push.push(back, forward, a, stats = stats)
        Push.push(back, forward, b, stats = stats)
        val current = stop(3, 0, 0)

        val result = Back.back(back, forward, current, stats = stats)

        assertEquals(b, result.target)
        assertTrue(result.popped)
        assertEquals(listOf(current), forward)
        assertEquals(listOf(a), back)
        assertEquals(1, stats.snapshot().poppedCount)

        // 目标与 current 相同：selfLoop 留痕。
        val loopBack = mutableListOf<Stop>(a)
        val loopForward = mutableListOf<Stop>()
        val loopStats = NavStackStats()
        val loopResult = Back.back(loopBack, loopForward, a, stats = loopStats)

        assertTrue(loopResult.selfLoop)
        assertEquals(1, loopStats.snapshot().selfLoopCount)
    }

    /** ⑨ 前进：空栈标 emptyStack 返 null；非空弹出并压 current 到 back。 */
    @Test
    fun `forward empty returns null, nonempty pops and pushes current`() {
        // 空栈。
        val back = mutableListOf<Stop>()
        val forward = mutableListOf<Stop>()
        val stats = NavStackStats()
        val emptyResult = Forward.forward(back, forward, stop(0), stats = stats)

        assertNull(emptyResult.target)
        assertTrue(emptyResult.emptyStack)

        // 构造前进栈：后退两次留下两条可前进路径。
        val fBack = mutableListOf<Stop>()
        val fForward = mutableListOf<Stop>()
        val fStats = NavStackStats()
        val a = stop(1)
        val b = stop(2)
        Push.push(fBack, fForward, a, stats = fStats)
        Push.push(fBack, fForward, b, stats = fStats)
        Back.back(fBack, fForward, stop(3), stats = fStats)
        Back.back(fBack, fForward, stop(4), stats = fStats)

        val current = stop(5)
        val result = Forward.forward(fBack, fForward, current, stats = fStats)

        assertNotNull(result.target)
        assertTrue(result.popped)
        assertEquals(listOf(current), fBack)
        // poppedCount 统计后退 + 前进成功弹出：两次 back 各弹一次，本次 forward 再弹一次，共 3。
        assertEquals(3, fStats.snapshot().poppedCount)
    }

    /** ⑩ 连续前进到空后再前进一次标 exhausted。 */
    @Test
    fun `forward after exhaustion marks exhausted`() {
        val back = mutableListOf<Stop>()
        val forward = mutableListOf<Stop>()
        val stats = NavStackStats()
        val a = stop(1)
        Push.push(back, forward, a, stats = stats)
        // 一次后退留下一条可前进路径。
        Back.back(back, forward, stop(2), stats = stats)

        // 第一次前进成功，前进栈变空。
        val first = Forward.forward(back, forward, stop(3), stats = stats)
        assertTrue(first.popped)
        assertTrue(forward.isEmpty())

        // 第二次：连续落空，标 exhausted。
        val second = Forward.forward(back, forward, stop(4), stats = stats)
        assertNull(second.target)
        assertTrue(second.exhausted)
        assertEquals(1, stats.snapshot().exhaustedCount)
    }

    /** ⑪ 统计计数与输入操作一致：压 / 退 / 进 / 非法 / 重复 / 弹出 / 空栈逐项对账。 */
    @Test
    fun `stats match recorded operations`() {
        val stats = NavStackStats()
        val back = mutableListOf<Stop>()
        val forward = mutableListOf<Stop>()

        Push.push(back, forward, stop(1), stats = stats)
        Push.push(back, forward, stop(2), stats = stats)
        Push.push(back, forward, Stop.of(-1, 0, 0, NavKind.TOC), stats = stats)
        Push.push(back, forward, stop(1), stats = stats) // 与栈顶不同（栈顶为2），合法再压
        Back.back(back, forward, stop(3), stats = stats)
        Forward.forward(back, forward, stop(4), stats = stats)
        Back.back(mutableListOf(), mutableListOf(), stop(5), stats = stats)
        Forward.forward(mutableListOf(), mutableListOf(), stop(6), stats = stats)

        val snap = stats.snapshot()
        assertEquals(4, snap.pushCount)
        assertEquals(2, snap.backCount)
        assertEquals(2, snap.forwardCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(2, snap.poppedCount)
        // back 落空前为空栈；forward 成功一次后再落空属耗尽，记 exhausted。
        assertEquals(1, snap.emptyStackCount)
        assertEquals(1, snap.exhaustedCount)
        assertTrue(snap.maxDepth >= 0)
        assertTrue(snap.averageDepth >= 0.0)
    }
}
