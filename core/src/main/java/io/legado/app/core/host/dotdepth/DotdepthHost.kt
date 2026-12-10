package io.legado.app.core.host.dotdepth

/**
 * 压深凹陷判定宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 判定口径（按优先级自上而下，先命中先返回）：
 * - 压深、点径或纸厚为负：参数非法，进 Failed 态。
 * - 纸厚为 0：无法作比，进 Empty 态。
 * - 压深为 0：未起压，进 Empty 态。
 * - 压深超过纸厚 2/3：判压穿，进 Degraded 态。
 * - 其余为正常就绪态，文案键与建议均为空串。
 */
class DotdepthHost {

    private val recorder = DotdepthStatsRecorder()

    private var initialized = false
    private var last: DepthState = DepthState(0, 0, 0, 0, false, 0, DepthKind.None, "", "", "")
    private var lastMark: DepthMark = DepthMark.OK

    /**
     * 投递一个判定事件，返回压深只读快照。
     * 事件先归入判定或复位两条支路，判定前先累计 gauges 计数并登记时间戳，统计与凹陷口径解耦，复位只清轨迹不清累计。
     */
    fun accept(event: DepthEvent): DepthState = when (event) {
        is DepthEvent.Gauge -> gauge(event.depth, event.diameter, event.paperThickness, event.nowMs)
        is DepthEvent.Reset -> onReset()
    }

    /** 检查一组压深，返回凹陷比、压穿标记与建议深。 */
    fun gauge(depth: Int, diameter: Int, paperThickness: Int, nowMs: Long): DepthState {
        recorder.recordGauge(nowMs)
        if (depth < MIN_VALUE || diameter < MIN_VALUE || paperThickness < MIN_VALUE) {
            return fail(depth, diameter, paperThickness, "depth parameter invalid")
        }
        if (paperThickness == ZERO) {
            recorder.recordEmpty()
            initialized = true
            lastMark = DepthMark.EMPTY
            last = DepthState(
                depth = depth,
                diameter = diameter,
                paperThickness = paperThickness,
                ratio = ZERO,
                pierced = false,
                suggestedDepth = ZERO,
                kind = DepthKind.Empty,
                copyKey = KEY_EMPTY_THICK,
                suggestion = SUGGEST_EMPTY_THICK,
                reason = "paper thickness zero",
            )
            return last
        }
        if (depth == ZERO) {
            recorder.recordEmpty()
            initialized = true
            lastMark = DepthMark.EMPTY
            last = DepthState(
                depth = depth,
                diameter = diameter,
                paperThickness = paperThickness,
                ratio = ZERO,
                pierced = false,
                suggestedDepth = suggestDepth(paperThickness),
                kind = DepthKind.Empty,
                copyKey = KEY_EMPTY_DEPTH,
                suggestion = SUGGEST_EMPTY_DEPTH,
                reason = "depth zero",
            )
            return last
        }
        val ratio = depth * PERCENT_UNIT / paperThickness
        val pierced = depth * PIERCED_NUMERATOR > paperThickness * PIERCED_DENOMINATOR
        val suggestedDepth = suggestDepth(paperThickness)
        if (pierced) {
            recorder.recordPierced()
            initialized = true
            lastMark = DepthMark.PIERCED
            last = DepthState(
                depth = depth,
                diameter = diameter,
                paperThickness = paperThickness,
                ratio = ratio,
                pierced = true,
                suggestedDepth = suggestedDepth,
                kind = DepthKind.Pierced,
                copyKey = KEY_PIERCED,
                suggestion = SUGGEST_PIERCED,
                reason = "depth above two thirds of thickness",
            )
            return last
        }
        initialized = true
        lastMark = DepthMark.OK
        last = DepthState(
            depth = depth,
            diameter = diameter,
            paperThickness = paperThickness,
            ratio = ratio,
            pierced = false,
            suggestedDepth = suggestedDepth,
            kind = DepthKind.None,
            copyKey = "",
            suggestion = "",
            reason = "",
        )
        return last
    }

    /** 当前压深只读快照。 */
    fun state(): DepthState = last

    /** 当前宿主显式状态。 */
    fun stage(): DepthStage = when {
        !initialized -> DepthStage.Empty
        lastMark == DepthMark.EMPTY -> DepthStage.Empty
        lastMark == DepthMark.INVALID -> DepthStage.Failed
        lastMark == DepthMark.PIERCED -> DepthStage.Degraded
        else -> DepthStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): DotdepthStats = recorder.snapshot()

    private fun suggestDepth(paperThickness: Int): Int = paperThickness * PIERCED_DENOMINATOR / PIERCED_NUMERATOR

    private fun fail(depth: Int, diameter: Int, paperThickness: Int, reason: String): DepthState {
        recorder.recordInvalid()
        initialized = true
        lastMark = DepthMark.INVALID
        last = DepthState(
            depth = depth,
            diameter = diameter,
            paperThickness = paperThickness,
            ratio = ZERO,
            pierced = false,
            suggestedDepth = ZERO,
            kind = DepthKind.Invalid,
            copyKey = "",
            suggestion = "",
            reason = reason,
        )
        return last
    }

    private fun onReset(): DepthState {
        initialized = false
        lastMark = DepthMark.OK
        last = DepthState(0, 0, 0, 0, false, 0, DepthKind.None, "", "", "")
        return last
    }

    private companion object {
        const val MIN_VALUE: Int = 0
        const val ZERO: Int = 0
        const val PERCENT_UNIT: Int = 100
        const val PIERCED_NUMERATOR: Int = 3
        const val PIERCED_DENOMINATOR: Int = 2
        const val KEY_EMPTY_THICK: String = "dotdepth.empty.thickness"
        const val KEY_EMPTY_DEPTH: String = "dotdepth.nodepth"
        const val KEY_PIERCED: String = "dotdepth.pierced"
        const val SUGGEST_EMPTY_THICK: String = "补全纸厚后再判断凹陷程度"
        const val SUGGEST_EMPTY_DEPTH: String = "补足压深后再判断凹陷程度"
        const val SUGGEST_PIERCED: String = "降低压深至建议值，避免压穿纸面"
    }
}
