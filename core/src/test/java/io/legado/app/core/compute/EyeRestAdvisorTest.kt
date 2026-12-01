package io.legado.app.core.compute

import io.legado.app.core.compute.EyeRestAdvisor.EyeRestOutcome.Advise
import io.legado.app.core.compute.EyeRestAdvisor.EyeRestOutcome.InsufficientData
import io.legado.app.core.compute.EyeRestAdvisor.EyeRestOutcome.NotYet
import io.legado.app.core.compute.EyeRestAdvisor.EyeRestOutcome.Snoozed
import io.legado.app.core.compute.EyeRestAdvisor.Level
import io.legado.app.core.compute.EyeRestAdvisor.RestPrior
import io.legado.app.core.compute.EyeRestAdvisor.Segment
import io.legado.app.core.compute.EyeRestAdvisor.SegmentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [EyeRestAdvisor] 连续用眼与休息提醒纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：到点轻提示、未到点不提醒、挂机不计、短切后台不计、超 2 倍间隔
 * 升级中等、夜间缩短间隔、离页超阈休息归零、略过后降噪不刷屏、略过后超上限升级强提示、
 * 同段不重复、建议休息时长、下次时刻推算，以及基础间隔 0 / 夜间间隔越界 / 挂机阈 0 /
 * 休息阈 0 / 忽略上限 0 / 时间戳非有限 / 时段倒置等拒绝分支、同输入确定性。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class EyeRestAdvisorTest {

    /** 一分钟毫秒数：夹具片段时刻统一按分钟构造。 */
    private val min: Double = 60.0 * 1000.0

    /** 夹具基础间隔：45 分钟，与生产默认一致。 */
    private val baseMs: Double = EyeRestAdvisor.DEFAULT_BASE_INTERVAL_MS

    /** 夹具夜间间隔：30 分钟，短于基础间隔。 */
    private val nightMs: Double = EyeRestAdvisor.DEFAULT_NIGHT_INTERVAL_MS

    /** 夹具忽略上限：135 分钟（3 倍基础间隔）。 */
    private val capMs: Double = EyeRestAdvisor.DEFAULT_IGNORE_CAP_MS

    /** 夹具快捷构造片段；起止以分钟计。 */
    private fun seg(startMin: Double, endMin: Double, kind: SegmentKind): Segment =
        Segment(startMin * min, endMin * min, kind)

    @Test
    fun `到点首次提醒出轻提示并给休息时长与下次时刻`() {
        // 红点：达到基础间隔未出 Advise，或等级错判、休息时长非正、下次时刻未按间隔推算，断言会红。
        val segments = listOf(seg(0.0, 45.0, SegmentKind.ACTIVE))
        val result = EyeRestAdvisor.advise(segments, nowMs = 0.0, isNight = false)
        assertTrue(result is Advise)
        val advise = result as Advise
        assertEquals(Level.LIGHT, advise.level)
        assertTrue(advise.suggestedRestMs > 0.0)
        assertEquals(baseMs, advise.nextAt, 0.001)
    }

    @Test
    fun `未到点返回未到点并推算下次时刻`() {
        // 红点：未到间隔出了提醒，或下次时刻未按「间隔 − 已读」推算，断言会红。
        val segments = listOf(seg(0.0, 30.0, SegmentKind.ACTIVE))
        val result = EyeRestAdvisor.advise(segments, nowMs = 0.0, isNight = false)
        assertTrue(result is NotYet)
        val notYet = result as NotYet
        assertEquals(baseMs - 30.0 * min, notYet.nextAt, 0.001)
        assertTrue(notYet.reason.isNotBlank())
    }

    @Test
    fun `挂机片段不计入连续用眼时长`() {
        // 红点：挂机段被计入有效时长，累计会变成 38 分钟、下次时刻压到 7 分钟；断言 15 分钟会红。
        val segments = listOf(
            seg(0.0, 20.0, SegmentKind.ACTIVE),
            seg(20.0, 28.0, SegmentKind.IDLE),
            seg(28.0, 38.0, SegmentKind.ACTIVE),
        )
        val result = EyeRestAdvisor.advise(segments, nowMs = 0.0, isNight = false)
        assertTrue(result is NotYet)
        assertEquals(baseMs - 30.0 * min, (result as NotYet).nextAt, 0.001)
    }

    @Test
    fun `短切后台不计时长且保留连续用眼串`() {
        // 红点：短后台段被清零或被计时长，累计串断裂 / 时长错算，下次时刻断言会红。
        val segments = listOf(
            seg(0.0, 20.0, SegmentKind.ACTIVE),
            seg(20.0, 23.0, SegmentKind.BACKGROUND),
            seg(23.0, 33.0, SegmentKind.ACTIVE),
        )
        val result = EyeRestAdvisor.advise(segments, nowMs = 0.0, isNight = false)
        assertTrue(result is NotYet)
        assertEquals(baseMs - 30.0 * min, (result as NotYet).nextAt, 0.001)
    }

    @Test
    fun `累计超两倍间隔升级中等提示`() {
        // 红点：达到 2 倍间隔仍停在轻提示，或越级到强提示，等级断言会红。
        val segments = listOf(seg(0.0, 90.0, SegmentKind.ACTIVE))
        val result = EyeRestAdvisor.advise(segments, nowMs = 0.0, isNight = false)
        assertTrue(result is Advise)
        assertEquals(Level.MEDIUM, (result as Advise).level)
    }

    @Test
    fun `夜间间隔缩短夜间可提前提醒白天未到点`() {
        // 红点：夜间未取缩短间隔，或白天误用夜间间隔，两次等级 / 态断言会红。
        val segments = listOf(seg(0.0, 38.0, SegmentKind.ACTIVE))
        val night = EyeRestAdvisor.advise(segments, nowMs = 0.0, isNight = true)
        assertTrue(night is Advise)
        assertEquals(Level.LIGHT, (night as Advise).level)

        val day = EyeRestAdvisor.advise(segments, nowMs = 0.0, isNight = false)
        assertTrue(day is NotYet)
        assertEquals(baseMs - 38.0 * min, (day as NotYet).nextAt, 0.001)
    }

    @Test
    fun `离页超阈休息后连续计时归零`() {
        // 红点：长后台未清零，累计会算成 44 分钟、下次时刻压到 1 分钟；断言 41 分钟会红。
        val segments = listOf(
            seg(0.0, 40.0, SegmentKind.ACTIVE),
            seg(40.0, 46.0, SegmentKind.BACKGROUND),
            seg(46.0, 50.0, SegmentKind.ACTIVE),
        )
        val result = EyeRestAdvisor.advise(segments, nowMs = 0.0, isNight = false)
        assertTrue(result is NotYet)
        assertEquals(baseMs - 4.0 * min, (result as NotYet).nextAt, 0.001)
    }

    @Test
    fun `略过后未超忽略上限降噪不刷屏`() {
        // 红点：略过后仍出 Advise 刷屏，或下次时刻未按忽略上限余量推算，断言会红。
        val prior = RestPrior(alreadyAdvised = true, dismissed = true)
        val segments = listOf(seg(0.0, 50.0, SegmentKind.ACTIVE))
        val result = EyeRestAdvisor.advise(segments, nowMs = 0.0, isNight = false, prior = prior)
        assertTrue(result is Snoozed)
        assertEquals(capMs - 50.0 * min, (result as Snoozed).nextAt, 0.001)
    }

    @Test
    fun `略过后超忽略上限再升级强提示`() {
        // 红点：略过后超上限仍只降噪，未升级强提示，等级断言会红。
        val prior = RestPrior(alreadyAdvised = true, dismissed = true)
        val segments = listOf(seg(0.0, 140.0, SegmentKind.ACTIVE))
        val result = EyeRestAdvisor.advise(segments, nowMs = 0.0, isNight = false, prior = prior)
        assertTrue(result is Advise)
        assertEquals(Level.STRONG, (result as Advise).level)
    }

    @Test
    fun `同段已提醒未到升级点不重复提醒`() {
        // 红点：同一段已提醒过又重复出轻提示，降噪态断言会红。
        val prior = RestPrior(alreadyAdvised = true, dismissed = false, advisedLevel = Level.LIGHT)
        val segments = listOf(seg(0.0, 50.0, SegmentKind.ACTIVE))
        val result = EyeRestAdvisor.advise(segments, nowMs = 0.0, isNight = false, prior = prior)
        assertTrue(result is Snoozed)
        assertTrue((result as Snoozed).reason.isNotBlank())
    }

    @Test
    fun `同段已提醒升到更高等级再次出升级提醒`() {
        // 红点：从轻提示升到中等仍被降噪，或等级未随档位上调，等级断言会红。
        val prior = RestPrior(alreadyAdvised = true, dismissed = false, advisedLevel = Level.LIGHT)
        val segments = listOf(seg(0.0, 100.0, SegmentKind.ACTIVE))
        val result = EyeRestAdvisor.advise(segments, nowMs = 0.0, isNight = false, prior = prior)
        assertTrue(result is Advise)
        assertEquals(Level.MEDIUM, (result as Advise).level)
    }

    @Test
    fun `建议休息时长随等级递增且恒为正`() {
        // 红点：休息时长未随等级加长、出现非正或越级变短，顺序断言会红。
        val light = EyeRestAdvisor.advise(
            listOf(seg(0.0, 45.0, SegmentKind.ACTIVE)), nowMs = 0.0, isNight = false,
        ) as Advise
        val medium = EyeRestAdvisor.advise(
            listOf(seg(0.0, 100.0, SegmentKind.ACTIVE)), nowMs = 0.0, isNight = false,
        ) as Advise
        val strong = EyeRestAdvisor.advise(
            listOf(seg(0.0, 140.0, SegmentKind.ACTIVE)),
            nowMs = 0.0,
            isNight = false,
            prior = RestPrior(alreadyAdvised = true, dismissed = true),
        ) as Advise

        assertTrue(light.suggestedRestMs > 0.0)
        assertTrue(medium.suggestedRestMs >= light.suggestedRestMs)
        assertTrue(strong.suggestedRestMs >= medium.suggestedRestMs)
    }

    @Test
    fun `下次提醒时刻按当前时刻与所选间隔推算`() {
        // 红点：下次时刻未把注入的 nowMs 计入，或未按所选间隔余量推算，断言会红。
        val notYet = EyeRestAdvisor.advise(
            listOf(seg(0.0, 30.0, SegmentKind.ACTIVE)), nowMs = 10.0 * min, isNight = false,
        ) as NotYet
        assertEquals(10.0 * min + (baseMs - 30.0 * min), notYet.nextAt, 0.001)

        val advise = EyeRestAdvisor.advise(
            listOf(seg(0.0, 45.0, SegmentKind.ACTIVE)), nowMs = 10.0 * min, isNight = false,
        ) as Advise
        assertEquals(10.0 * min + baseMs, advise.nextAt, 0.001)
    }

    @Test
    fun `基础间隔为零显式拒绝`() {
        // 红点：间隔 ≤0 被静默夹取或落默认值，拒绝态断言会红。
        val segments = listOf(seg(0.0, 10.0, SegmentKind.ACTIVE))
        val result = EyeRestAdvisor.advise(
            segments, nowMs = 0.0, isNight = false, baseIntervalMs = 0.0,
        )
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `同输入两次判定结果一致确定性`() {
        // 红点：纯函数出现随机 / 顺序相关偏差，两次结果相等断言会红。
        val segments = listOf(seg(0.0, 45.0, SegmentKind.ACTIVE))
        val first = EyeRestAdvisor.advise(segments, nowMs = 0.0, isNight = false)
        val second = EyeRestAdvisor.advise(segments, nowMs = 0.0, isNight = false)
        assertEquals(first, second)
    }

    @Test
    fun `夜间间隔不短于基础间隔显式拒绝`() {
        // 红点：夜间间隔反长 / 等于白天被放行，拒绝态断言会红。
        val segments = listOf(seg(0.0, 10.0, SegmentKind.ACTIVE))
        val result = EyeRestAdvisor.advise(
            segments, nowMs = 0.0, isNight = true, nightIntervalMs = baseMs,
        )
        assertTrue(result is InsufficientData)
    }

    @Test
    fun `挂机阈为零显式拒绝`() {
        val segments = listOf(seg(0.0, 10.0, SegmentKind.ACTIVE))
        val result = EyeRestAdvisor.advise(
            segments, nowMs = 0.0, isNight = false, idleThresholdMs = 0.0,
        )
        assertTrue(result is InsufficientData)
    }

    @Test
    fun `休息阈为零显式拒绝`() {
        val segments = listOf(seg(0.0, 10.0, SegmentKind.ACTIVE))
        val result = EyeRestAdvisor.advise(
            segments, nowMs = 0.0, isNight = false, restThresholdMs = 0.0,
        )
        assertTrue(result is InsufficientData)
    }

    @Test
    fun `忽略上限为零显式拒绝`() {
        val segments = listOf(seg(0.0, 10.0, SegmentKind.ACTIVE))
        val result = EyeRestAdvisor.advise(
            segments, nowMs = 0.0, isNight = false, ignoreCapMs = 0.0,
        )
        assertTrue(result is InsufficientData)
    }

    @Test
    fun `时间戳非有限显式拒绝`() {
        // 红点：NaN / Infinity 被当合法时间戳参与判定，拒绝态断言会红。
        val byNow = EyeRestAdvisor.advise(
            listOf(seg(0.0, 10.0, SegmentKind.ACTIVE)), nowMs = Double.NaN, isNight = false,
        )
        assertTrue(byNow is InsufficientData)

        val bySegment = EyeRestAdvisor.advise(
            listOf(Segment(0.0, Double.POSITIVE_INFINITY, SegmentKind.ACTIVE)),
            nowMs = 0.0,
            isNight = false,
        )
        assertTrue(bySegment is InsufficientData)
    }

    @Test
    fun `片段时段倒置显式拒绝`() {
        // 红点：结束早于开始被静默纠正或忽略，拒绝态断言会红。
        val segments = listOf(seg(10.0, 5.0, SegmentKind.ACTIVE))
        val result = EyeRestAdvisor.advise(segments, nowMs = 0.0, isNight = false)
        assertTrue(result is InsufficientData)
    }

    @Test
    fun `空片段列表尚未累积有效阅读`() {
        // 红点：空轨迹被当成非法拒绝，或直接出提醒；应落未到点并给整间隔后的下次时刻。
        val result = EyeRestAdvisor.advise(emptyList(), nowMs = 0.0, isNight = false)
        assertTrue(result is NotYet)
        assertEquals(baseMs, (result as NotYet).nextAt, 0.001)
    }
}
