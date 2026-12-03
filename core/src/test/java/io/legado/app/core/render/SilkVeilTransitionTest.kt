package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章节切换纱幕叠层转场口径契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：三段贝塞尔控制点原样落快照；进场起点 0、尾段收敛回 0；夜间色温较昼间偏暖；
 * 暗内容浓度 / 不透明度上浮、亮内容不增浓；时长随长度单调生长并贴上界；屏蔽窗口覆盖全
 * 时长；时长 0 / 负短路；负长度、昼夜缺失、非有限值落 InsufficientData；色温 / 不透明度
 * 越界落 Degraded 并夹回端点；同输入两次求解逐项相等。
 */
class SilkVeilTransitionTest {

    private fun plan(
        contentLength: Int = 3000,
        contentBrightness: Double = 0.5,
        dayNight: SilkVeilTransitionContract.DayNightMode? = SilkVeilTransitionContract.DayNightMode.DAY,
        baseColorTempK: Double = 5000.0,
        baseOpacity: Double = 0.5,
        durationHintMs: Double = 300.0,
    ) = SilkVeilTransitionContract.Contract.plan(
        contentLength, contentBrightness, dayNight, baseColorTempK, baseOpacity, durationHintMs,
    )

    private fun requirePlanned(outcome: SilkVeilTransitionContract.SilkVeilOutcome)
        : SilkVeilTransitionContract.SilkVeilOutcome.Planned {
        assertTrue("应 Planned，实得 $outcome", outcome is SilkVeilTransitionContract.SilkVeilOutcome.Planned)
        return outcome as SilkVeilTransitionContract.SilkVeilOutcome.Planned
    }

    private fun requireDegraded(outcome: SilkVeilTransitionContract.SilkVeilOutcome)
        : SilkVeilTransitionContract.SilkVeilOutcome.Degraded {
        assertTrue("应 Degraded，实得 $outcome", outcome is SilkVeilTransitionContract.SilkVeilOutcome.Degraded)
        return outcome as SilkVeilTransitionContract.SilkVeilOutcome.Degraded
    }

    private fun requireShortCircuited(outcome: SilkVeilTransitionContract.SilkVeilOutcome)
        : SilkVeilTransitionContract.SilkVeilOutcome.ShortCircuited {
        assertTrue("应 ShortCircuited，实得 $outcome",
            outcome is SilkVeilTransitionContract.SilkVeilOutcome.ShortCircuited)
        return outcome as SilkVeilTransitionContract.SilkVeilOutcome.ShortCircuited
    }

    private fun requireInsufficientData(outcome: SilkVeilTransitionContract.SilkVeilOutcome)
        : SilkVeilTransitionContract.SilkVeilOutcome.InsufficientData {
        assertTrue("应 InsufficientData，实得 $outcome",
            outcome is SilkVeilTransitionContract.SilkVeilOutcome.InsufficientData)
        return outcome as SilkVeilTransitionContract.SilkVeilOutcome.InsufficientData
    }

    @Test
    fun concentrationCurve_hasThreeSegmentsWithControlPoints() {
        // 三段：进场急启 / 中段缓持 / 尾段收敛；控制点坐标与契约常量逐位相等。
        val curve = SilkVeilTransitionContract.Contract.DEFAULT_CURVE
        val enter = SilkVeilTransitionContract.Contract.SEGMENT_ENTER
        val hold = SilkVeilTransitionContract.Contract.SEGMENT_HOLD
        val exit = SilkVeilTransitionContract.Contract.SEGMENT_EXIT
        assertEquals("曲线必须恰为三段", 3, curve.segments.size)
        assertEquals(enter, curve.segments[0])
        assertEquals(hold, curve.segments[1])
        assertEquals(exit, curve.segments[2])

        assertEquals(0.0, enter.startProgress.toDouble(), 1e-12)
        assertEquals(1.0 / 3.0, hold.startProgress, 1e-12)
        assertEquals(2.0 / 3.0, exit.startProgress, 1e-12)
        assertEquals(1.0, exit.endProgress.toDouble(), 1e-12)
        assertEquals(0.08, enter.cp1.x.toDouble(), 1e-12); assertEquals(0.28, enter.cp1.y.toDouble(), 1e-12)
        assertEquals(0.20, enter.cp2.x.toDouble(), 1e-12); assertEquals(0.72, enter.cp2.y.toDouble(), 1e-12)
        assertEquals(0.40, hold.cp1.x.toDouble(), 1e-12); assertEquals(0.86, hold.cp1.y.toDouble(), 1e-12)
        assertEquals(0.60, hold.cp2.x.toDouble(), 1e-12); assertEquals(0.94, hold.cp2.y.toDouble(), 1e-12)
        assertEquals(0.78, exit.cp1.x.toDouble(), 1e-12); assertEquals(0.58, exit.cp1.y.toDouble(), 1e-12)
        assertEquals(0.92, exit.cp2.x.toDouble(), 1e-12); assertEquals(0.12, exit.cp2.y.toDouble(), 1e-12)
    }

    @Test
    fun concentrationAtEnterStart_isZero() {
        // 进场起点：纱幕未起浓度为 0；改坏段一 y0 会红。
        val c0 = SilkVeilTransitionContract.Contract.concentrationAt(
            SilkVeilTransitionContract.Contract.DEFAULT_CURVE, 0.0)
        assertEquals(0.0, c0, 1e-12)
    }

    @Test
    fun concentrationAtExitEnd_convergesToZero() {
        // 尾段收敛：进度 1.0 纱幕完全收回浓度为 0；改坏段三 y3 会红。
        val cEnd = SilkVeilTransitionContract.Contract.concentrationAt(
            SilkVeilTransitionContract.Contract.DEFAULT_CURVE, 1.0)
        assertEquals(0.0, cEnd, 1e-12)
    }

    @Test
    fun nightVeilWarmsColorTemp_versusDay() {
        // 同一基准色温：夜间偏移后低于昼间（更暖），偏移量即 NIGHT_WARM_SHIFT_K。
        val day = requirePlanned(plan(dayNight = SilkVeilTransitionContract.DayNightMode.DAY))
        val night = requirePlanned(plan(dayNight = SilkVeilTransitionContract.DayNightMode.NIGHT))
        assertTrue("夜间色温应低于昼间：昼 ${day.veil.veilColorTempK}，夜 ${night.veil.veilColorTempK}",
            night.veil.veilColorTempK < day.veil.veilColorTempK)
        assertEquals(SilkVeilTransitionContract.Contract.NIGHT_WARM_SHIFT_K,
            day.veil.veilColorTempK - night.veil.veilColorTempK, 1e-12)
    }

    @Test
    fun darkContentGetsDenserVeil() {
        // 暗底层（0.1）峰值浓度与不透明度必须高于亮底层（0.9）；暗内容防闪白增浓。
        val dark = requirePlanned(plan(contentBrightness = 0.1))
        val bright = requirePlanned(plan(contentBrightness = 0.9))
        assertTrue("暗内容浓度应高于亮内容：暗 ${dark.veil.peakConcentration}，亮 ${bright.veil.peakConcentration}",
            dark.veil.peakConcentration > bright.veil.peakConcentration)
        assertTrue("暗内容不透明度应高于亮内容：暗 ${dark.veil.veilOpacity}，亮 ${bright.veil.veilOpacity}",
            dark.veil.veilOpacity > bright.veil.veilOpacity)
    }

    @Test
    fun brightContent_notThickenedBeyondBase() {
        // 全亮底层暗度为 0：不透明度与峰值浓度取基准，不叠加暗内容增益。
        val bright = requirePlanned(plan(contentBrightness = 1.0, baseOpacity = 0.5))
        assertEquals(0.5, bright.veil.veilOpacity.toDouble(), 1e-12)
        assertEquals(SilkVeilTransitionContract.Contract.BASE_PEAK_CONCENTRATION,
            bright.veil.peakConcentration, 1e-12)
    }

    @Test
    fun durationGrowsWithContentLength() {
        // 软区间内：内容越长过场越久；同诉求时长，后者必须更长。
        val short = requirePlanned(plan(contentLength = 100, durationHintMs = 300.0))
        val long = requirePlanned(plan(contentLength = 6000, durationHintMs = 300.0))
        assertTrue("时长应随长度增长：短 ${short.durationMs}ms，长 ${long.durationMs}ms",
            long.durationMs > short.durationMs)
    }

    @Test
    fun durationCappedAtUpperBound() {
        // 超长内容：时长不再生长，贴 MAX_DURATION_MS 上界，避免转场拖沓。
        val huge = requirePlanned(plan(contentLength = 100000, durationHintMs = 500.0))
        assertEquals(SilkVeilTransitionContract.Contract.MAX_DURATION_MS, huge.durationMs, 1e-12)
    }

    @Test
    fun blockingWindow_coversFullDuration() {
        // 窗口起点 0、终点对齐时长；起 / 中 / 止拦截，窗口外放行。
        val planned = requirePlanned(plan(contentLength = 3000, durationHintMs = 300.0))
        val window = planned.veil.blockWindow
        assertEquals(0.0, window.blockStartMs.toDouble(), 1e-12)
        assertEquals(planned.durationMs, window.blockEndMs, 1e-12)
        assertTrue("开场时刻应拦截", SilkVeilTransitionContract.Contract.isBlockedAt(planned.veil, 0.0))
        assertTrue("中段时刻应拦截",
            SilkVeilTransitionContract.Contract.isBlockedAt(planned.veil, planned.durationMs / 2.0))
        assertTrue("收场时刻应拦截",
            SilkVeilTransitionContract.Contract.isBlockedAt(planned.veil, planned.durationMs))
        assertFalse("窗口外时刻应放行",
            SilkVeilTransitionContract.Contract.isBlockedAt(planned.veil, planned.durationMs + 1.0))
    }

    @Test
    fun zeroDuration_shortCircuited() {
        // 时长诉求为 0：无法构成轨迹，落 ShortCircuited，不进 Planned。
        val short = requireShortCircuited(plan(durationHintMs = 0.0))
        assertEquals(0.0, short.veil.blockWindow.blockEndMs.toDouble(), 1e-12)
    }

    @Test
    fun negativeDuration_shortCircuited() {
        // 时长诉求为负：同 0 时长短路，理由须写明非法值。
        val short = requireShortCircuited(plan(durationHintMs = -50.0))
        assertTrue("理由应写明负时长", short.reason.contains("-50.0"))
    }

    @Test
    fun negativeLength_rejectedAsInsufficientData() {
        // 内容长度为负：无统计语义，落 InsufficientData，不夹到 0 兜底。
        val insufficient = requireInsufficientData(plan(contentLength = -1))
        assertTrue("理由应写明负长度", insufficient.reason.contains("-1"))
    }

    @Test
    fun missingDayNight_rejectedAsInsufficientData() {
        // 昼夜参数缺失：null 不就近取昼 / 夜兜底，落 InsufficientData。
        requireInsufficientData(plan(dayNight = null))
    }

    @Test
    fun colorTempOutOfRange_rejectedAsDegradedAndClamped() {
        // 色温越界：夜间偏移后暖过下限，落 Degraded 并夹回 MIN_COLOR_TEMP_K。
        val degraded = requireDegraded(
            plan(baseColorTempK = 2000.0, dayNight = SilkVeilTransitionContract.DayNightMode.NIGHT))
        assertEquals(SilkVeilTransitionContract.Contract.MIN_COLOR_TEMP_K,
            degraded.veil.veilColorTempK, 1e-12)
        assertTrue("理由应写明暖过下限", degraded.reason.contains("暖过下限"))
    }

    @Test
    fun opacityOutOfRange_rejectedAsDegradedAndClamped() {
        // 不透明度越界：超出 [0,1] 夹回上界并落 Degraded，不静默截断通过。
        val degraded = requireDegraded(plan(baseOpacity = 1.5))
        assertEquals(1.0, degraded.veil.veilOpacity.toDouble(), 1e-12)
        assertTrue("理由应写明不透明度越界", degraded.reason.contains("不透明度越界"))
    }

    @Test
    fun nonFiniteInput_rejectedAsInsufficientData() {
        // 非有限值（NaN）沿参数链污染结果，入口即落 InsufficientData。
        requireInsufficientData(plan(contentBrightness = Double.NaN))
    }

    @Test
    fun deterministic_sameInputYieldsEqualSnapshot() {
        // 同输入两次求解：浓度 / 不透明度 / 色温 / 亮度 / 时长 / 窗口 / 曲线逐项相等。
        val first = requirePlanned(plan())
        val second = requirePlanned(plan())
        assertEquals(first.durationMs, second.durationMs, 1e-12)
        assertEquals(first.veil.peakConcentration, second.veil.peakConcentration, 1e-12)
        assertEquals(first.veil.veilOpacity, second.veil.veilOpacity, 1e-12)
        assertEquals(first.veil.veilColorTempK, second.veil.veilColorTempK, 1e-12)
        assertEquals(first.veil.contentBrightness, second.veil.contentBrightness, 1e-12)
        assertEquals(first.veil.blockWindow, second.veil.blockWindow)
        assertEquals(first.veil.curve, second.veil.curve)
    }
}
