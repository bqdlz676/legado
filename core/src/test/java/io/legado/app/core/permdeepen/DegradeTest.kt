package io.legado.app.core.permdeepen

import io.legado.app.core.permdeepen.degrade.DegradeChain
import io.legado.app.core.permdeepen.degrade.DegradeOutcome
import io.legado.app.core.permdeepen.degrade.DegradeRoute
import io.legado.app.core.permdeepen.degrade.DegradeRunner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 降级路径单测（纯 JVM，不依赖 Android 运行时）。
 * 锁定：按预置顺序退让、首条可用承接、不可用步长留痕、后续未尝试补齐、
 * 全链失败兜底说明、空链条收口、空白说明回落默认句、确定性、时刻戳透传。
 */
class DegradeTest {

    private fun run(
        chain: DegradeChain = DegradeChain.Default,
        availability: Map<DegradeRoute, Boolean> = emptyMap(),
        fallbackNote: String = "",
        nowMs: Long = 1736200000000L,
    ): DegradeOutcome = DegradeRunner.run(chain, availability, fallbackNote, nowMs)

    @Test
    fun `first viable route in preset order is chosen`() {
        // 主路径：首条可用退路承接成功，选中 READ_ONLY。
        val outcome = run(availability = mapOf(DegradeRoute.READ_ONLY to true))
        assertTrue("承接成功", outcome.succeeded)
        assertEquals("选中首条退路", DegradeRoute.READ_ONLY, outcome.chosenRoute)
    }

    @Test
    fun `chosen trace marks attempted and succeeded`() {
        // 留痕口径：承接步长 attempted / succeeded 同为 true。
        val outcome = run(availability = mapOf(DegradeRoute.USE_CACHE to true))
        val chosenTrace = outcome.traces.first { it.route == DegradeRoute.USE_CACHE }
        assertTrue("进入裁决", chosenTrace.attempted)
        assertTrue("承接成功", chosenTrace.succeeded)
    }

    @Test
    fun `traces cover every step of the chain`() {
        // 每步留痕：四条退路各落一条记录，不多不少。
        val outcome = run(availability = mapOf(DegradeRoute.READ_ONLY to true))
        assertEquals("留痕条数对齐链条", 4, outcome.traces.size)
    }

    @Test
    fun `routes after chosen one are recorded as skipped`() {
        // 前置承接后：后续步长不进裁决，attempted 为 false，留痕补齐到链尾。
        val outcome = run(availability = mapOf(DegradeRoute.READ_ONLY to true))
        val later = outcome.traces.filter { !it.attempted }
        assertEquals("后续跳过 3 步", 3, later.size)
        assertTrue("跳过步长均未成功", later.all { !it.succeeded })
    }

    @Test
    fun `unavailable first route falls through to second viable`() {
        // 退让顺序：首条不可用，落到第二条可用退路，选中 USE_CACHE。
        val outcome = run(
            availability = mapOf(
                DegradeRoute.READ_ONLY to false,
                DegradeRoute.USE_CACHE to true,
            ),
        )
        assertEquals("选中第二条退路", DegradeRoute.USE_CACHE, outcome.chosenRoute)
        val firstTrace = outcome.traces.first()
        assertTrue("首步进入裁决", firstTrace.attempted)
        assertFalse("首步未承接", firstTrace.succeeded)
    }

    @Test
    fun `whole chain failure leaves no chosen route`() {
        // 全链失败：无退路承接，选中退路为 null。
        val outcome = run(availability = emptyMap())
        assertFalse("未承接", outcome.succeeded)
        assertNull("无选中退路", outcome.chosenRoute)
    }

    @Test
    fun `whole chain failure keeps caller fallback note`() {
        // 兜底说明：调用方给的文案原样带出，成功回执不带说明。
        val note = "当前功能离线可用，联网恢复后自动继续。"
        val failed = run(fallbackNote = note)
        assertEquals("兜底说明透传", note, failed.fallbackNote)
        val succeeded = run(availability = mapOf(DegradeRoute.USE_CACHE to true))
        assertEquals("成功回执说明为空", "", succeeded.fallbackNote)
    }

    @Test
    fun `blank fallback note falls back to default sentence`() {
        // 空白说明：回落默认兜底句，保证回执文案恒非空。
        val outcome = run(fallbackNote = "   ")
        assertTrue("默认兜底句非空", outcome.fallbackNote.isNotEmpty())
        assertEquals("回落默认句", "全部退路均不可用，本功能暂不可用。", outcome.fallbackNote)
    }

    @Test
    fun `empty chain closes straight to fallback outcome`() {
        // 空链条：无退路可走，留痕空表，兜底说明独立收口。
        val emptyChain = DegradeChain(primary = "tiny", routes = emptyList())
        val outcome = run(chain = emptyChain, fallbackNote = "暂无可用退路。")
        assertFalse("空链条未承接", outcome.succeeded)
        assertEquals("空留痕", 0, outcome.traces.size)
        assertEquals("空链条兜底说明", "暂无可用退路。", outcome.fallbackNote)
    }

    @Test
    fun `same chain and availability produce identical outcome`() {
        // 确定性：同一份输入两轮裁决，结论 / 选中退路 / 留痕逐项一致。
        val availability = mapOf(DegradeRoute.MANUAL_INPUT to true)
        val first = run(availability = availability)
        val second = run(availability = availability)
        assertEquals("承接结论一致", first.succeeded, second.succeeded)
        assertEquals("选中退路一致", first.chosenRoute, second.chosenRoute)
        assertEquals("留痕条数一致", first.traces.size, second.traces.size)
        first.traces.zip(second.traces).forEach { (a, b) ->
            assertEquals("步长下标一致", a.stepIndex, b.stepIndex)
            assertEquals("退路一致", a.route, b.route)
            assertEquals("成功标记一致", a.succeeded, b.succeeded)
        }
    }

    @Test
    fun `trace step indexes follow preset chain order`() {
        // 顺序回源：留痕下标按链条 0..n-1 排列，与退路次序对齐。
        val outcome = run(availability = mapOf(DegradeRoute.DISABLE_FEATURE to true))
        assertEquals("下标序列", (0..3).toList(), outcome.traces.map { it.stepIndex })
    }

    @Test
    fun `degrade timestamp is injected and passed through`() {
        // 时刻戳：入参 nowMs 原样透传，本包不读系统时钟。
        val outcome = run(nowMs = 1736209999111L)
        assertEquals("时刻透传", 1736209999111L, outcome.atMs)
    }
}
