package io.legado.app.core.audio

import io.legado.app.core.audio.SfxPriorityPolicy.LowerPriorityStrategy
import io.legado.app.core.audio.SfxPriorityPolicy.Occupant
import io.legado.app.core.audio.SfxPriorityPolicy.SfxCategory
import io.legado.app.core.audio.SfxPriorityPolicy.SfxRequest
import io.legado.app.core.audio.SfxPriorityPolicy.SfxVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SfxPriorityPolicy] 音效优先级与打断裁决单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：翻页 > 提示 > 气泡 > 长音；同类同刻新请求丢弃留痕；
 * 高打断低、低按策略排队 / 丢弃且策略原样回传；全局静音一律抑制；长音被打断带需恢复标记；
 * 未知类别 / 超并发 / 时长非法 / 空闲各有封闭分支；纯函数同输入两次一致。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class SfxPriorityPolicyTest {

    /** 夹具快捷构造请求；未给时长默认 80ms，非法时长用例单独覆盖。 */
    private fun req(id: String, category: String, durationMs: Long = 80): SfxRequest =
        SfxRequest(id = id, category = category, durationMs = durationMs)

    /** 夹具快捷构造既有占用。 */
    private fun occ(id: String, category: SfxCategory, durationMs: Long = 80): Occupant =
        Occupant(occupantId = id, category = category, durationMs = durationMs)

    /** 夹具快捷裁决；占用列表与策略位按用例给定。 */
    private fun decide(
        request: SfxRequest,
        occupants: List<Occupant> = emptyList(),
        muted: Boolean = false,
        strategy: LowerPriorityStrategy = LowerPriorityStrategy.QUEUE,
    ): SfxVerdict = SfxPriorityPolicy.decide(request, occupants, muted, strategy)

    @Test
    fun `空闲无占用新请求正常播放不报错`() {
        // 红点：空闲被误判成排队 / 丢弃 / 报错，子类型或请求 id 断言会红。
        val verdict = decide(req("r1", "翻页"))
        val play = verdict as SfxVerdict.Play
        assertEquals("r1", play.request.id)
    }

    @Test
    fun `同类同刻新请求丢弃并留痕到同类占用方`() {
        // 红点：同类被错误打断 / 排队，或留痕占用方取错，子类型与 occupantId 断言会红。
        val verdict = decide(
            request = req("r2", "气泡"),
            occupants = listOf(occ("o1", SfxCategory.BUBBLE)),
        )
        val dropped = verdict as SfxVerdict.DropSameCategory
        assertEquals("o1", dropped.occupantId)
        assertEquals("r2", dropped.request.id)
    }

    @Test
    fun `翻页高优先级打断气泡低优先级占用`() {
        // 红点：优先级反序（气泡压住翻页）、或打断清单漏占用，子类型与清单断言会红。
        val verdict = decide(
            request = req("r3", "翻页"),
            occupants = listOf(occ("o1", SfxCategory.BUBBLE)),
        )
        val interrupt = verdict as SfxVerdict.Interrupt
        assertEquals(1, interrupt.interrupted.size)
        assertEquals("o1", interrupt.interrupted.first().occupantId)
        assertFalse(interrupt.needsResume)
    }

    @Test
    fun `提示优先级打断气泡与长音占用`() {
        // 红点：提示名次低于气泡 / 长音，或打断清单缺路，清单条数断言会红。
        val verdict = decide(
            request = req("r4", "提示"),
            occupants = listOf(
                occ("o1", SfxCategory.BUBBLE),
                occ("o2", SfxCategory.AMBIENT),
            ),
        )
        val interrupt = verdict as SfxVerdict.Interrupt
        assertEquals(2, interrupt.interrupted.size)
    }

    @Test
    fun `长音被打断需恢复标记为真供上层续播`() {
        // 红点：长音被打断后 needsResume 未置真，上层续播标记丢失，布尔断言会红。
        val verdict = decide(
            request = req("r5", "提示"),
            occupants = listOf(occ("o1", SfxCategory.AMBIENT)),
        )
        val interrupt = verdict as SfxVerdict.Interrupt
        assertTrue(interrupt.needsResume)
    }

    @Test
    fun `非长音被打断不标需恢复`() {
        // 红点：短音效被误标需恢复，上层会错误续播长音，布尔断言会红。
        val verdict = decide(
            request = req("r6", "翻页"),
            occupants = listOf(occ("o1", SfxCategory.BUBBLE)),
        )
        val interrupt = verdict as SfxVerdict.Interrupt
        assertFalse(interrupt.needsResume)
    }

    @Test
    fun `低优先级气泡遇翻页占用按策略排队`() {
        // 红点：低优先级被错误打断 / 丢弃，或策略位未原样回传，子类型与策略断言会红。
        val verdict = decide(
            request = req("r7", "气泡"),
            occupants = listOf(occ("o1", SfxCategory.PAGE_TURN)),
            strategy = LowerPriorityStrategy.QUEUE,
        )
        val queued = verdict as SfxVerdict.Queued
        assertEquals(LowerPriorityStrategy.QUEUE, queued.strategy)
        assertEquals(1, queued.heldBy.size)
        assertEquals("o1", queued.heldBy.first().occupantId)
    }

    @Test
    fun `低优先级长音遇提示占用按策略丢弃`() {
        // 红点：策略位 DROP 被错误走排队分支，子类型与策略断言会红。
        val verdict = decide(
            request = req("r8", "长音"),
            occupants = listOf(occ("o1", SfxCategory.NOTICE)),
            strategy = LowerPriorityStrategy.DROP,
        )
        val dropped = verdict as SfxVerdict.DroppedByStrategy
        assertEquals(LowerPriorityStrategy.DROP, dropped.strategy)
        assertEquals("r8", dropped.request.id)
    }

    @Test
    fun `排队时既有占用清单保持不动`() {
        // 红点：占用清单被重排 / 裁剪 / 替换，持有方 id 序列断言会红。
        val occupants = listOf(
            occ("o1", SfxCategory.PAGE_TURN),
            occ("o2", SfxCategory.NOTICE),
        )
        val verdict = decide(req("r9", "长音"), occupants, strategy = LowerPriorityStrategy.QUEUE)
        val queued = verdict as SfxVerdict.Queued
        assertEquals(listOf("o1", "o2"), queued.heldBy.map { it.occupantId })
    }

    @Test
    fun `全局静音一律抑制既有占用也不发声`() {
        // 红点：静音下仍走打断 / 播放分支，子类型断言会红。
        val verdict = decide(
            request = req("r10", "翻页"),
            occupants = listOf(occ("o1", SfxCategory.PAGE_TURN)),
            muted = true,
        )
        val suppressed = verdict as SfxVerdict.Suppressed
        assertEquals("r10", suppressed.request.id)
    }

    @Test
    fun `静音优先于类别与时长校验直接抑制`() {
        // 红点：静音位被后置，先判未知类别 / 时长非法而漏掉抑制态，子类型断言会红。
        val verdict = decide(
            request = req("r11", "不存在的类别", durationMs = -3),
            occupants = emptyList(),
            muted = true,
        )
        assertTrue(verdict is SfxVerdict.Suppressed)
    }

    @Test
    fun `未知类别走未知类别态不兜底成最低档`() {
        // 红点：未知名被静默兜底成长音等最低档，子类型或类别断言会红。
        val verdict = decide(req("r12", "雷电"))
        val unknown = verdict as SfxVerdict.UnknownCategory
        assertEquals("雷电", unknown.rawCategory)
    }

    @Test
    fun `时长为零入参非法`() {
        // 红点：零时长被静默按合法播放，子类型断言会红。
        val verdict = decide(req("r13", "气泡", durationMs = 0))
        val invalid = verdict as SfxVerdict.InvalidArgument
        assertTrue(invalid.reason.contains("0"))
    }

    @Test
    fun `时长为负入参非法`() {
        // 红点：负时长被当作合法请求排队 / 播放，子类型断言会红。
        val verdict = decide(req("r14", "提示", durationMs = -5))
        val invalid = verdict as SfxVerdict.InvalidArgument
        assertTrue(invalid.reason.contains("-5"))
    }

    @Test
    fun `四路占用后第五路非抢占请求走超并发态并列被拒者`() {
        // 红点：满并发仍放行排队 / 播放，或被拒者清单缺失，子类型与清单断言会红。
        val occupants = listOf(
            occ("o1", SfxCategory.NOTICE),
            occ("o2", SfxCategory.NOTICE),
            occ("o3", SfxCategory.PAGE_TURN),
            occ("o4", SfxCategory.NOTICE),
        )
        val verdict = decide(req("r15", "气泡"), occupants, strategy = LowerPriorityStrategy.QUEUE)
        val over = verdict as SfxVerdict.OverConcurrent
        assertEquals(4, over.limit)
        assertEquals(4, over.occupied.size)
    }

    @Test
    fun `超并发即使排队策略也先拒绝不入队`() {
        // 红点：满并发下 QUEUE 策略仍把请求排进队，越过并发闸，子类型断言会红。
        val occupants = (1..4).map { occ("o$it", SfxCategory.PAGE_TURN) }
        val verdict = decide(req("r16", "长音"), occupants, strategy = LowerPriorityStrategy.QUEUE)
        assertTrue(verdict is SfxVerdict.OverConcurrent)
    }

    @Test
    fun `同输入两次裁决结果一致确定性`() {
        // 红点：裁决读了时钟 / 无序遍历导致两次结果分叉，相等断言会红。
        val occupants = listOf(
            occ("o1", SfxCategory.BUBBLE),
            occ("o2", SfxCategory.AMBIENT),
        )
        val first = decide(req("r17", "翻页"), occupants, strategy = LowerPriorityStrategy.DROP)
        val second = decide(req("r17", "翻页"), occupants, strategy = LowerPriorityStrategy.DROP)
        assertEquals(first, second)
    }

    @Test
    fun `翻页为最高优先级可打断长音背景占用`() {
        // 红点：翻页名次被排到长音之后，打断分支走错，子类型断言会红。
        val verdict = decide(
            request = req("r18", "翻页"),
            occupants = listOf(occ("o1", SfxCategory.AMBIENT)),
        )
        val interrupt = verdict as SfxVerdict.Interrupt
        assertEquals(1, interrupt.interrupted.size)
        assertTrue(interrupt.needsResume)
    }

    @Test
    fun `打断态新请求随结论带出供接线层播放`() {
        // 红点：打断结论丢了新请求标识，接线层拿不到胜方，请求 id 断言会红。
        val verdict = decide(
            request = req("r19", "提示"),
            occupants = listOf(occ("o1", SfxCategory.BUBBLE)),
        )
        val interrupt = verdict as SfxVerdict.Interrupt
        assertEquals("r19", interrupt.request.id)
    }
}
