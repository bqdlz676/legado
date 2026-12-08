package io.legado.app.core.host.jumpcalc

import kotlin.math.min

/**
 * 跳转目标计算宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 换算口径：
 * - 滑动条先钳位到 0..1000；越界不拒收，落 Degraded 态并留痕 clamped。
 * - 章节总数必须不小于 1；小于 1 按非法处理，进 Failed 态，不臆造章节。
 * - 全书千分位位置按章节总数均分：章节序号由位置整除章节段长得到，
 *   章内偏移取段落内位置折算到千分位，两端钳位，保证可回查。
 */
class JumpcalcHost {

    private val recorder = JumpcalcStatsRecorder()

    private var initialized = false
    private var last: CalcState = CalcState(0, 0, 0, 0, 0, "")
    private var lastMark: CalcMark = CalcMark.OK

    /** 投递一个计算事件，返回目标只读快照。 */
    fun accept(event: CalcEvent): CalcState = when (event) {
        is CalcEvent.Compute -> compute(event.slider, event.totalChapters, event.nowMs)
        is CalcEvent.Reset -> onReset()
    }

    /** 按滑动条值与章节总数计算跳转目标。 */
    fun compute(slider: Int, totalChapters: Int, nowMs: Long): CalcState {
        recorder.recordComputed(nowMs)
        if (totalChapters < MIN_CHAPTERS) {
            recorder.recordInvalid()
            initialized = true
            lastMark = CalcMark.INVALID
            last = CalcState(
                sliderRaw = slider,
                slider = 0,
                targetChapter = 0,
                chapterOffset = 0,
                totalChapters = totalChapters,
                reason = "total chapters invalid",
            )
            return last
        }
        val clampedSlider = slider.coerceIn(SLIDER_MIN, SLIDER_MAX)
        val clamped = clampedSlider != slider
        if (clamped) {
            recorder.recordClamped()
        }
        val chapterIdx = min(totalChapters - 1, clampedSlider * totalChapters / SLIDER_MAX)
        val segmentLen = SLIDER_MAX / totalChapters
        val chapterOffset = if (totalChapters == 1) {
            clampedSlider
        } else {
            val inSegment = clampedSlider - chapterIdx * segmentLen
            (inSegment * SLIDER_MAX / segmentLen).coerceIn(OFFSET_MIN, OFFSET_MAX)
        }
        initialized = true
        lastMark = if (clamped) CalcMark.CLAMPED else CalcMark.OK
        last = CalcState(
            sliderRaw = slider,
            slider = clampedSlider,
            targetChapter = chapterIdx + 1,
            chapterOffset = chapterOffset,
            totalChapters = totalChapters,
            reason = "",
        )
        return last
    }

    /** 当前目标只读快照。 */
    fun state(): CalcState = last

    /** 当前宿主显式状态。 */
    fun stage(): CalcStage = when {
        !initialized -> CalcStage.Empty
        lastMark == CalcMark.INVALID -> CalcStage.Failed
        lastMark == CalcMark.CLAMPED -> CalcStage.Degraded
        else -> CalcStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): JumpcalcStats = recorder.snapshot()

    private fun onReset(): CalcState {
        initialized = false
        lastMark = CalcMark.OK
        last = CalcState(0, 0, 0, 0, 0, "")
        return last
    }

    private companion object {
        const val MIN_CHAPTERS: Int = 1
        const val SLIDER_MIN: Int = 0
        const val SLIDER_MAX: Int = 1000
        const val OFFSET_MIN: Int = 0
        const val OFFSET_MAX: Int = 999
    }
}
