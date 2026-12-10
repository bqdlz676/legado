package io.legado.app.core.host.duskstep

/**
 * 五段切分计算器（纯 JVM 可单测）：给出段边界分钟数、把任意分钟落入对应段。
 *
 * 等值归属写死为左闭右开：minute == 某段起点，归入该段；minute == 某段终点，归入下一段。
 * 边界退化（相邻边界相等）允许存在，对应段时长为 0，不判非法。
 */
class DuskstepHost {

    /**
     * 校验边界是否合法。
     * 先查越界（BAD_BOUNDARY）再查顺序（BAD_ORDER）：越界是数据错，顺序是关系错，分开回传。
     */
    fun validate(boundaries: StepBoundaries): Int {
        val outOfRange = boundaries.asList().any { it < 0 || it > StepBoundaries.DAY_MINUTES }
        if (outOfRange) return StepCode.BAD_BOUNDARY

        val ordered = boundaries.morningTwilightStart <= boundaries.sunrise &&
            boundaries.sunrise <= boundaries.sunset &&
            boundaries.sunset <= boundaries.eveningTwilightEnd
        return if (ordered) StepCode.OK else StepCode.BAD_ORDER
    }

    /**
     * 把单个分钟落入五段之一。
     * 分支按时间从早到晚递进，每段都是左闭右开；相等值落入下一判断对应的段。
     */
    fun classify(minute: Int, boundaries: StepBoundaries): StepClassifyResult {
        // 查询分钟必须落在当日 0..1439；1440 属次日，判越界。
        if (minute < 0 || minute >= StepBoundaries.DAY_MINUTES) {
            return StepClassifyResult.invalid(StepCode.BAD_MINUTE, minute, "查询分钟越界: $minute")
        }
        val boundaryCode = validate(boundaries)
        if (boundaryCode != StepCode.OK) {
            return StepClassifyResult.invalid(boundaryCode, minute, StepCode.message(boundaryCode))
        }

        val label = labelOf(minute, boundaries)
        return StepClassifyResult(
            code = StepCode.OK,
            label = label,
            segmentIndex = label.ordinal,
            minute = minute,
            note = "落入 ${label.display}",
        )
    }

    /** 纯落段判定：抽出供 plan 与 classify 复用，保证两处口径一致。 */
    private fun labelOf(minute: Int, boundaries: StepBoundaries): SegmentLabel = when {
        // 前夜：0 到晨昏起点之前；恰等于起点不归本段。
        minute < boundaries.morningTwilightStart -> SegmentLabel.NIGHT_MORNING
        // 晨昏：[起点, 日出)；恰等于日出不归本段。
        minute < boundaries.sunrise -> SegmentLabel.TWILIGHT_MORNING
        // 昼：[日出, 日落)；恰等于日落不归本段。
        minute < boundaries.sunset -> SegmentLabel.DAY
        // 暮：[日落, 夜后起点)；恰等于终点不归本段。
        minute < boundaries.eveningTwilightEnd -> SegmentLabel.TWILIGHT_EVENING
        // 夜后：[终点, 1440)。
        else -> SegmentLabel.NIGHT_EVENING
    }

    /**
     * 生成整日五段计划。
     * 首尾两段分别补齐到 0 与 1440，保证五段拼接覆盖完整一日，时长之和恒为 1440。
     */
    fun plan(boundaries: StepBoundaries): StepPlanResult {
        val boundaryCode = validate(boundaries)
        if (boundaryCode != StepCode.OK) {
            return StepPlanResult.invalid(boundaryCode, StepCode.message(boundaryCode))
        }

        val segments = listOf(
            buildSegment(SegmentLabel.NIGHT_MORNING, 0, boundaries.morningTwilightStart),
            buildSegment(
                SegmentLabel.TWILIGHT_MORNING,
                boundaries.morningTwilightStart,
                boundaries.sunrise,
            ),
            buildSegment(SegmentLabel.DAY, boundaries.sunrise, boundaries.sunset),
            buildSegment(
                SegmentLabel.TWILIGHT_EVENING,
                boundaries.sunset,
                boundaries.eveningTwilightEnd,
            ),
            buildSegment(
                SegmentLabel.NIGHT_EVENING,
                boundaries.eveningTwilightEnd,
                StepBoundaries.DAY_MINUTES,
            ),
        )
        return StepPlanResult(
            code = StepCode.OK,
            segments = segments,
            note = "五段拼接覆盖 0..1440",
        )
    }

    /** 构造单段：起点终点直接透传，时长由 Segment 自身计算。 */
    private fun buildSegment(label: SegmentLabel, start: Int, end: Int): Segment =
        Segment(label, start, end)

    /** 取指定标签的段时长；计划非法时返回 0，避免外部再判空计划后取段。 */
    fun durationOf(plan: StepPlanResult, label: SegmentLabel): Int {
        if (!plan.isOk) return 0
        return plan.segmentOf(label).duration
    }

    /** 是否为白昼分钟：classify 结果之外的便捷判据，供权重模块引用。 */
    fun isDaytime(minute: Int, boundaries: StepBoundaries): Boolean =
        labelOf(minute, boundaries) == SegmentLabel.DAY

    /** 边界口述描述：四段分钟拼成一行；文案收口在此，日志与空态展示共用同一串格式。 */
    fun describe(boundaries: StepBoundaries): String =
        "晨昏 ${boundaries.morningTwilightStart} / 日出 ${boundaries.sunrise} / " +
            "日落 ${boundaries.sunset} / 夜止 ${boundaries.eveningTwilightEnd}"

    /** 取分钟所在的整段：先出计划再按包含关系定位，口径与 classify 完全一致。 */
    fun segmentAt(minute: Int, boundaries: StepBoundaries): Segment? {
        val plan = plan(boundaries)
        if (!plan.isOk || minute < 0 || minute >= StepBoundaries.DAY_MINUTES) return null
        return plan.segments.firstOrNull { it.contains(minute) }
    }

    /** 四段边界按时间顺序打包：上游展示刻度直接取用，不必再按字段名重复排一遍顺序。 */
    fun boundaryMinutes(boundaries: StepBoundaries): List<Int> = boundaries.asList()

    /** 昼段时长：plan 结果中 DAY 段的分钟数；非法计划回 0，与 durationOf 同口径。 */
    fun dayDuration(plan: StepPlanResult): Int =
        durationOf(plan, SegmentLabel.DAY)
}
