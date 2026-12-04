package io.legado.app.core.compute

import io.legado.app.core.compute.ChapterPrefetchPolicy.NetworkSnapshot
import io.legado.app.core.compute.ChapterPrefetchPolicy.PrefetchDecision
import io.legado.app.core.compute.ChapterPrefetchPolicy.PrefetchDecision.PrefetchAfter
import io.legado.app.core.compute.ChapterPrefetchPolicy.PrefetchDecision.PrefetchNext
import io.legado.app.core.compute.ChapterPrefetchPolicy.PrefetchDecision.Skip
import io.legado.app.core.compute.ChapterPrefetchPolicy.PrefetchInput
import io.legado.app.core.compute.ChapterPrefetchPolicy.VerdictGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ChapterPrefetchPolicy] 翻章预取决策纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：离线 / 计费网 / 已缓存强制跳过；速度 / 页数 / 剩余率缺失或
 * 非法落 [PrefetchDecision.InsufficientData]；弱网降级延后；章末窗口双阈值同时满足才
 * 立即预取；抖动抑制须连续 [ChapterPrefetchPolicy.JITTER_STABLE_COUNT] 次一致才翻转。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class ChapterPrefetchPolicyTest {

    /** 测试基线：非离线、非计费、非弱网，未缓存，8 秒/页，剩 1 页，剩余率 10%。 */
    private val normalOnline = NetworkSnapshot(offline = false, metered = false, weak = false)

    private fun input(
        speed: Float? = 8f,
        remaining: Int? = 1,
        ratio: Float = 0.1f,
        network: NetworkSnapshot = normalOnline,
        cached: Boolean = false,
    ): PrefetchInput = PrefetchInput(
        averagePageSeconds = speed,
        remainingPages = remaining,
        chapterRemainingRatio = ratio,
        network = network,
        nextChapterCached = cached,
    )

    @Test
    fun `临近章末且链路正常立即预取下一章`() {
        // 红点：章末双阈值任一被放宽或收紧，本用例类型断言会红（剩 1 页、率 0.1 应进窗口）。
        val result = ChapterPrefetchPolicy.rawDecision(input())
        assertTrue(result is PrefetchNext)
    }

    @Test
    fun `距章末较远延后预取并给出延迟页数`() {
        // 红点：延后量漏扣立即预取阈值，6 页应延后 4 页（6 - END_REMAINING_PAGES），断言会红。
        val result = ChapterPrefetchPolicy.rawDecision(input(remaining = 6, ratio = 0.6f))
        assertTrue(result is PrefetchAfter)
        val after = result as PrefetchAfter
        assertEquals(4, after.delayPages)
        assertTrue(after.reason.isNotBlank())
    }

    @Test
    fun `离线网络强制跳过预取`() {
        // 红点：离线闸被放到时机判断之后，链路正常用例的 Skip 类型断言会红。
        val offline = NetworkSnapshot(offline = true, metered = false, weak = false)
        val result = ChapterPrefetchPolicy.rawDecision(input(network = offline))
        assertTrue(result is Skip)
        assertTrue((result as Skip).reason.isNotBlank())
    }

    @Test
    fun `计费网络强制跳过预取`() {
        // 红点：计费闸未独立成强制分支，计费网会落延后 / 立即分支，类型断言会红。
        val metered = NetworkSnapshot(offline = false, metered = true, weak = false)
        val result = ChapterPrefetchPolicy.rawDecision(input(network = metered))
        assertTrue(result is Skip)
    }

    @Test
    fun `弱网降级为延后预取而非立即预取`() {
        // 红点：弱网被当成正常链路，剩 1 页会落 PrefetchNext；延后页数应固定为 WEAK_DELAY_PAGES。
        val weak = NetworkSnapshot(offline = false, metered = false, weak = true)
        val result = ChapterPrefetchPolicy.rawDecision(input(network = weak))
        assertTrue(result is PrefetchAfter)
        val after = result as PrefetchAfter
        assertEquals(ChapterPrefetchPolicy.WEAK_DELAY_PAGES, after.delayPages)
    }

    @Test
    fun `下一章缓存已命中跳过重复预取`() {
        // 红点：缓存闸缺失，已命中用例会按正常时机走 PrefetchNext / After，类型断言会红。
        val result = ChapterPrefetchPolicy.rawDecision(input(cached = true))
        assertTrue(result is Skip)
    }

    @Test
    fun `阅读速度极慢跳过预取`() {
        // 红点：极慢阈值闸缺失，90 秒/页会按正常速度进入章末窗口落 PrefetchNext，类型断言会红。
        val result = ChapterPrefetchPolicy.rawDecision(input(speed = 90f))
        assertTrue(result is Skip)
    }

    @Test
    fun `阅读速度样本不足落数据不足`() {
        // 红点：null 速度被静默按默认速度入账，会落时机分支；InsufficientData 类型断言会红。
        val result = ChapterPrefetchPolicy.rawDecision(input(speed = null))
        assertTrue(result is PrefetchDecision.InsufficientData)
        assertTrue((result as PrefetchDecision.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `剩余页数未知落数据不足`() {
        // 红点：null 页数被兜底成 0 或默认值，会落跳过 / 延后分支；InsufficientData 断言会红。
        val result = ChapterPrefetchPolicy.rawDecision(input(remaining = null))
        assertTrue(result is PrefetchDecision.InsufficientData)
    }

    @Test
    fun `剩余页数为负落数据不足`() {
        // 红点：负页数被夹到 0 入账，会落章末窗口；InsufficientData 类型断言会红。
        val result = ChapterPrefetchPolicy.rawDecision(input(remaining = -1))
        assertTrue(result is PrefetchDecision.InsufficientData)
    }

    @Test
    fun `章节剩余率越界落数据不足`() {
        // 红点：越界率被 coerceIn 静默夹回 [0,1]，会落时机分支；InsufficientData 断言会红。
        val result = ChapterPrefetchPolicy.rawDecision(input(ratio = 1.5f))
        assertTrue(result is PrefetchDecision.InsufficientData)
    }

    @Test
    fun `章节剩余率为 NaN 落数据不足`() {
        // 红点：NaN 未在数据闸拦截，比较时会误入延后分支；InsufficientData 类型断言会红。
        val result = ChapterPrefetchPolicy.rawDecision(input(ratio = Float.NaN))
        assertTrue(result is PrefetchDecision.InsufficientData)
    }

    @Test
    fun `无历史状态时候选直接成为稳定决策`() {
        // 红点：首次判定误套抑制逻辑返回空闸门，闸门稳定值断言会红。
        val (decision, gate) = ChapterPrefetchPolicy.evaluate(input(), null)
        assertTrue(decision is PrefetchNext)
        assertEquals(PrefetchNext, gate.stable)
        assertEquals(null, gate.pending)
        assertEquals(1, gate.streak)
    }

    @Test
    fun `抖动抑制：首次反向候选不翻转稳定决策`() {
        // 红点：闸门未压抖动，第一次离线候选就直接翻成 Skip；对外应仍守住旧稳定决策 PrefetchNext。
        val seed = VerdictGate(stable = PrefetchNext, pending = null, streak = 1)
        val offline = NetworkSnapshot(offline = true, metered = false, weak = false)
        val (decision, gate) = ChapterPrefetchPolicy.evaluate(input(network = offline), seed)
        assertTrue(decision is PrefetchNext)
        assertTrue(gate.pending is Skip)
        assertEquals(1, gate.streak)
    }

    @Test
    fun `抖动抑制：连续两次一致后翻转稳定决策`() {
        // 红点：连续次数未达阈值即翻转，第二次评估就会落 Skip；应在第二次同向后才翻成 Skip。
        val seed = VerdictGate(stable = PrefetchNext, pending = null, streak = 1)
        val offline = NetworkSnapshot(offline = true, metered = false, weak = false)
        val (firstDecision, firstGate) = ChapterPrefetchPolicy.evaluate(input(network = offline), seed)
        assertTrue(firstDecision is PrefetchNext)

        val (secondDecision, secondGate) = ChapterPrefetchPolicy.evaluate(input(network = offline), firstGate)
        assertTrue(secondDecision is Skip)
        assertEquals(ChapterPrefetchPolicy.JITTER_STABLE_COUNT, firstGate.streak + 1)
        assertNotNull(secondGate)
        assertEquals(Skip::class, secondGate.stable::class)
    }

    @Test
    fun `候选与稳定同向时累计连续次数且清掉待翻转候选`() {
        // 红点：同向候选未累计 streak，或残留旧 pending；第二次同向后 streak 应 +1、pending 应为 null。
        val seed = VerdictGate(stable = PrefetchNext, pending = Skip("旧候选"), streak = 1)
        val (decision, gate) = ChapterPrefetchPolicy.evaluate(input(), seed)
        assertTrue(decision is PrefetchNext)
        assertEquals(null, gate.pending)
        assertEquals(2, gate.streak)
    }
}
