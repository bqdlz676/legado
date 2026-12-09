package io.legado.app.core.audio.ttsplan

import io.legado.app.core.audio.ttsplan.prosody.ProsodyCurvePlanner
import io.legado.app.core.audio.ttsplan.prosody.ProsodyCurvePlanner.ProsodyVerdict
import io.legado.app.core.audio.ttsplan.prosody.ProsodyInheritance
import io.legado.app.core.audio.ttsplan.prosody.ProsodyRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ProsodyCurvePlanner] 语速音高曲线单测（纯 JVM，只用 org.junit）。
 * 断言回源生产件口径：缺段继承、越界钳制留痕、非有限值拒绝、相邻平滑判定、
 * 线性插值与 fraction 钳制、单段无衔接、确定性；每条用例标注改坏哪条会红。
 */
class ProsodyTest {

    /** 夹具快捷规划。 */
    private fun plan(vararg req: ProsodyRequest): ProsodyVerdict =
        ProsodyCurvePlanner.plan(req.toList())

    /** 取正常结论解析段；红点：结论不是 Normal。 */
    private fun segmentsOf(verdict: ProsodyVerdict) =
        (verdict as ProsodyVerdict.Normal).segments

    @Test
    fun `空请求判输入为空不出曲线`() {
        // 红点：空列表照算出默认段，或抛异常。
        val verdict = plan()
        assertTrue(verdict is ProsodyVerdict.EmptyInput)
    }

    @Test
    fun `首段缺参数继承基线倍率并标记来源`() {
        // 红点：首段缺项留 null / 0，或继承标记没置位。
        val verdict = plan(ProsodyRequest("首段"))
        val seg = segmentsOf(verdict).single()
        assertEquals(ProsodyInheritance.BASELINE_SPEED, seg.speed, 1e-6f)
        assertEquals(ProsodyInheritance.BASELINE_PITCH, seg.pitch, 1e-6f)
        assertTrue(seg.inheritedSpeed)
        assertTrue(seg.inheritedPitch)
    }

    @Test
    fun `后续段缺参数继承前段已解析值`() {
        // 红点：第二段缺语速回基线而不是沿用上一段，曲线中段跳回原速。
        val verdict = plan(
            ProsodyRequest("一段", speed = 1.3f, pitch = 1.1f),
            ProsodyRequest("二段"),
        )
        val segs = segmentsOf(verdict)
        assertEquals(1.3f, segs[1].speed, 1e-6f)
        assertEquals(1.1f, segs[1].pitch, 1e-6f)
        assertTrue(segs[1].inheritedSpeed)
        assertTrue(segs[1].inheritedPitch)
    }

    @Test
    fun `语速越界钳制到上下限并留痕`() {
        // 红点：越界语速穿出 [0.5, 2.0]，或钳制不写 notes。
        val verdict = plan(
            ProsodyRequest("慢", speed = 0.1f),
            ProsodyRequest("快", speed = 3.0f),
        )
        val normal = verdict as ProsodyVerdict.Normal
        assertEquals(0.5f, normal.segments[0].speed, 1e-6f)
        assertEquals(2.0f, normal.segments[1].speed, 1e-6f)
        assertTrue(normal.notes.any { it.contains("语速") })
    }

    @Test
    fun `音高越界钳制到上下限并留痕`() {
        val verdict = plan(
            ProsodyRequest("低", pitch = 0.2f),
            ProsodyRequest("高", pitch = 2.8f),
        )
        val normal = verdict as ProsodyVerdict.Normal
        assertEquals(0.5f, normal.segments[0].pitch, 1e-6f)
        assertEquals(2.0f, normal.segments[1].pitch, 1e-6f)
        assertTrue(normal.notes.any { it.contains("音高") })
    }

    @Test
    fun `非有限语速判不可受理`() {
        // 红点：NaN / 无穷大被静默钳制或照算。
        val verdict = plan(ProsodyRequest("坏", speed = Float.NaN))
        assertTrue(verdict is ProsodyVerdict.Rejected)
    }

    @Test
    fun `非有限音高判不可受理`() {
        val verdict = plan(ProsodyRequest("坏", pitch = Float.POSITIVE_INFINITY))
        assertTrue(verdict is ProsodyVerdict.Rejected)
    }

    @Test
    fun `相邻段差值在容差内判平滑衔接`() {
        // 红点：微小差值被误判为跳变，触发多余衔接斜坡。
        val verdict = plan(
            ProsodyRequest("甲", speed = 1.0f, pitch = 1.0f),
            ProsodyRequest("乙", speed = 1.02f, pitch = 1.03f),
        )
        val transition = (verdict as ProsodyVerdict.Normal).transitions.single()
        assertTrue(transition.smooth)
    }

    @Test
    fun `相邻段差值超容差判非平滑`() {
        // 红点：大幅跳变被误判平滑，接线层漏做过渡斜坡。
        val verdict = plan(
            ProsodyRequest("甲", speed = 1.0f, pitch = 1.0f),
            ProsodyRequest("乙", speed = 1.8f, pitch = 1.0f),
        )
        val transition = (verdict as ProsodyVerdict.Normal).transitions.single()
        assertFalse(transition.smooth)
    }

    @Test
    fun `段间线性插值起终点与中点取值正确`() {
        // 红点：插值方向反、中点偏离线性，或端点不取两端值。
        val normal = plan(
            ProsodyRequest("甲", speed = 1.0f, pitch = 1.0f),
            ProsodyRequest("乙", speed = 2.0f, pitch = 1.5f),
        ) as ProsodyVerdict.Normal
        val transition = normal.transitions.single()
        val start = ProsodyCurvePlanner.interpolate(transition, 0f)
        val end = ProsodyCurvePlanner.interpolate(transition, 1f)
        val mid = ProsodyCurvePlanner.interpolate(transition, 0.5f)
        assertEquals(1.0f, start.speed, 1e-6f)
        assertEquals(2.0f, end.speed, 1e-6f)
        assertEquals(1.5f, mid.speed, 1e-6f)
        assertEquals(1.25f, mid.pitch, 1e-6f)
    }

    @Test
    fun `插值 fraction 越界钳制到端点`() {
        // 红点：fraction 出 [0,1] 时插值穿到端点外。
        val normal = plan(
            ProsodyRequest("甲", speed = 1.0f, pitch = 1.0f),
            ProsodyRequest("乙", speed = 2.0f, pitch = 1.5f),
        ) as ProsodyVerdict.Normal
        val transition = normal.transitions.single()
        val below = ProsodyCurvePlanner.interpolate(transition, -2f)
        val above = ProsodyCurvePlanner.interpolate(transition, 5f)
        assertEquals(1.0f, below.speed, 1e-6f)
        assertEquals(2.0f, above.speed, 1e-6f)
    }

    @Test
    fun `单段请求无衔接记录`() {
        // 红点：单段凭空出一条自衔接过渡。
        val normal = plan(ProsodyRequest("孤段", speed = 1.2f)) as ProsodyVerdict.Normal
        assertEquals(0, normal.transitions.size)
    }

    @Test
    fun `显式参数不标记为继承`() {
        val seg = segmentsOf(plan(ProsodyRequest("明给", speed = 1.2f, pitch = 0.9f))).single()
        assertFalse(seg.inheritedSpeed)
        assertFalse(seg.inheritedPitch)
    }

    @Test
    fun `同输入两次规划结果逐字段一致`() {
        // 红点：纯函数被时钟 / 随机量污染，两次结果漂移。
        val reqs = listOf(
            ProsodyRequest("一", speed = 1.1f),
            ProsodyRequest("二"),
            ProsodyRequest("三", pitch = 1.2f),
        )
        val first = ProsodyCurvePlanner.plan(reqs) as ProsodyVerdict.Normal
        val second = ProsodyCurvePlanner.plan(reqs) as ProsodyVerdict.Normal
        assertEquals(first.segments.toString(), second.segments.toString())
        assertEquals(first.transitions.toString(), second.transitions.toString())
        assertEquals(first.notes, second.notes)
    }
}
