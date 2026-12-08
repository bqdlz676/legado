package io.legado.app.core.host.hoopframeblank

/**
 * 绣地兜底状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定顺序写死：先查非数（任一 NaN 即按全 NaN 兜底，局部 NaN 无法夹紧也归此类），
 * 再查绣地零值、针距零值、负线粗，最后查超上限与低于下限。顺序不可换：
 * 非数优先于大小比较，否则 NaN 参与大于/小于比较会全部落空；零值优先于极微，
 * 否则 0 会被误判成低于下限。所有分支都回确定对象，不抛异常、不留 null。
 * nowMs 仅入参透传，不取系统时钟。
 */
class HoopframeblankHost {

    /** 当前兜底结论（不可变，外部只读）。 */
    var state: BlankResolution = blankResolution(BlankReason.NORMAL)
        private set

    /** 宿主显式二态：Ready 参数可用；Degraded 已兜底到安全默认值。 */
    var stage: BlankStage = BlankStage.Ready
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.NORMAL
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: HoopframeblankStats = HoopframeblankStats.Empty
        private set

    /**
     * 事件入口。
     * 事件先计入累计统计再分流，归因与夹紧收口在本层，视觉层只按二态取安全参数与文案键。
     */
    fun dispatch(event: BlankEvent): BlankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResolution {
        state = resolve(e.widthMm, e.heightMm, e.spacingMm, e.threadMm)
        return state
    }

    /**
     * 公开兜底入口：壳层可直接调，不经过事件也能拿到确定结论。
     * 适用条件：四类参数任意取值（含 NaN、零、负、极巨极微）；返回对象字段非空。
     */
    fun resolve(
        widthMm: Double,
        heightMm: Double,
        spacingMm: Double,
        threadMm: Double,
    ): BlankResolution {
        // 第一闸：任一参数为 NaN，夹紧无从谈起，整包回默认值。
        if (widthMm.isNaN() || heightMm.isNaN() || spacingMm.isNaN() || threadMm.isNaN()) {
            return settle(BlankReason.ALL_NAN, widthMm, heightMm, spacingMm, threadMm)
        }
        // 第二闸：绣地边长非正，没有布面可落针，补默认绣地尺寸。
        if (widthMm <= 0.0 || heightMm <= 0.0) {
            return settle(BlankReason.EMPTY_GROUND, widthMm, heightMm, spacingMm, threadMm)
        }
        // 第三闸：针距非正，无法分格，补默认针距。
        if (spacingMm <= 0.0) {
            return settle(BlankReason.ZERO_SPACING, widthMm, heightMm, spacingMm, threadMm)
        }
        // 第四闸：线粗为负，穿绕余量不可估算，补默认线粗。
        if (threadMm < 0.0) {
            return settle(BlankReason.NEGATIVE_THREAD, widthMm, heightMm, spacingMm, threadMm)
        }
        // 第五闸：任一参数超上限，按上限夹紧，避免界面尺寸爆掉。
        if (widthMm > MAX_LIMIT || heightMm > MAX_LIMIT || spacingMm > MAX_LIMIT || threadMm > MAX_LIMIT) {
            return settle(BlankReason.EXTREME_LARGE, widthMm, heightMm, spacingMm, threadMm)
        }
        // 第六闸：任一正数低于下限，抬到下限，避免分度退化成零。
        if (widthMm < MIN_LIMIT || heightMm < MIN_LIMIT || spacingMm < MIN_LIMIT || threadMm < MIN_LIMIT) {
            return settle(BlankReason.EXTREME_SMALL, widthMm, heightMm, spacingMm, threadMm)
        }
        // 正常参数：安全值即原值，不做夹紧。
        return settle(BlankReason.NORMAL, widthMm, heightMm, spacingMm, threadMm)
    }

    private fun settle(
        reason: BlankReason,
        rawWidth: Double,
        rawHeight: Double,
        rawSpacing: Double,
        rawThread: Double,
    ): BlankResolution {
        val safe = safeValues(reason, rawWidth, rawHeight, rawSpacing, rawThread)
        val recovered = reason != BlankReason.NORMAL
        val resolution = BlankResolution(
            reason = reason,
            messageKey = messageKeyFor(reason),
            adviceKey = adviceKeyFor(reason),
            recovered = recovered,
            caseLabel = labelFor(reason),
            rawWidthMm = if (rawWidth.isNaN()) 0.0 else rawWidth,
            rawHeightMm = if (rawHeight.isNaN()) 0.0 else rawHeight,
            rawSpacingMm = if (rawSpacing.isNaN()) 0.0 else rawSpacing,
            rawThreadMm = if (rawThread.isNaN()) 0.0 else rawThread,
            safeWidthMm = safe.first,
            safeHeightMm = safe.second,
            safeSpacingMm = safe.third,
            safeThreadMm = safe.fourth,
        )
        stats = accumulate(stats, reason)
        lastMark = markFor(reason)
        lastHint = resolution.messageKey
        stage = if (recovered) BlankStage.Degraded else BlankStage.Ready
        return resolution
    }

    /** 按类别出夹紧后的安全值；各类别只动自己那一项，其余尽量保留可用原值。 */
    private fun safeValues(
        reason: BlankReason,
        width: Double,
        height: Double,
        spacing: Double,
        thread: Double,
    ): Quad {
        return when (reason) {
            BlankReason.EMPTY_GROUND -> Quad(
                DEFAULT_GROUND,
                DEFAULT_GROUND,
                if (spacing > 0.0) spacing else DEFAULT_SPACING,
                if (thread > 0.0) thread else DEFAULT_THREAD,
            )
            BlankReason.ZERO_SPACING -> Quad(
                clampMax(width),
                clampMax(height),
                DEFAULT_SPACING,
                if (thread > 0.0) clampMax(thread) else DEFAULT_THREAD,
            )
            BlankReason.NEGATIVE_THREAD -> Quad(clampMax(width), clampMax(height), clampMax(spacing), DEFAULT_THREAD)
            BlankReason.ALL_NAN -> Quad(DEFAULT_GROUND, DEFAULT_GROUND, DEFAULT_SPACING, DEFAULT_THREAD)
            BlankReason.EXTREME_LARGE -> Quad(
                clampMax(width),
                clampMax(height),
                clampMax(spacing),
                clampMax(thread),
            )
            BlankReason.EXTREME_SMALL -> Quad(
                clampMin(width),
                clampMin(height),
                clampMin(spacing),
                clampMin(thread),
            )
            BlankReason.NORMAL -> Quad(width, height, spacing, thread)
        }
    }

    /** 超上限夹紧：大于上限的压回上限，其余原样。 */
    private fun clampMax(x: Double): Double = if (x > MAX_LIMIT) MAX_LIMIT else x

    /** 低于下限抬起：小于下限的抬到下限，其余原样。 */
    private fun clampMin(x: Double): Double = if (x < MIN_LIMIT) MIN_LIMIT else x

    /** 统计累加：按类别分流计数，兜底类同时累计 recovered。 */
    private fun accumulate(base: HoopframeblankStats, reason: BlankReason): HoopframeblankStats {
        val recovered = if (reason == BlankReason.NORMAL) 0 else 1
        return when (reason) {
            BlankReason.NORMAL -> base.copy(normalCount = base.normalCount + 1)
            BlankReason.EMPTY_GROUND -> base.copy(
                recoveredCount = base.recoveredCount + recovered,
                emptyGroundCount = base.emptyGroundCount + 1,
            )
            BlankReason.ZERO_SPACING -> base.copy(
                recoveredCount = base.recoveredCount + recovered,
                zeroSpacingCount = base.zeroSpacingCount + 1,
            )
            BlankReason.NEGATIVE_THREAD -> base.copy(
                recoveredCount = base.recoveredCount + recovered,
                negativeThreadCount = base.negativeThreadCount + 1,
            )
            BlankReason.ALL_NAN -> base.copy(
                recoveredCount = base.recoveredCount + recovered,
                allNanCount = base.allNanCount + 1,
            )
            BlankReason.EXTREME_LARGE -> base.copy(
                recoveredCount = base.recoveredCount + recovered,
                extremeLargeCount = base.extremeLargeCount + 1,
            )
            BlankReason.EXTREME_SMALL -> base.copy(
                recoveredCount = base.recoveredCount + recovered,
                extremeSmallCount = base.extremeSmallCount + 1,
            )
        }
    }

    private fun onReset(): BlankResolution {
        state = blankResolution(BlankReason.NORMAL)
        stage = BlankStage.Ready
        lastMark = BlankMark.NORMAL
        lastHint = ""
        return state
    }

    /** 六类兜底的独立工厂：壳层缺参时可直接取默认结论，不依赖入参。 */
    fun emptyGround(): BlankResolution = settle(BlankReason.EMPTY_GROUND, 0.0, 0.0, 0.0, 0.0)

    fun zeroSpacing(): BlankResolution = settle(BlankReason.ZERO_SPACING, DEFAULT_GROUND, DEFAULT_GROUND, 0.0, DEFAULT_THREAD)

    fun negativeThread(): BlankResolution = settle(BlankReason.NEGATIVE_THREAD, DEFAULT_GROUND, DEFAULT_GROUND, DEFAULT_SPACING, -1.0)

    fun allNan(): BlankResolution = settle(BlankReason.ALL_NAN, Double.NaN, Double.NaN, Double.NaN, Double.NaN)

    fun extremeLarge(): BlankResolution = settle(BlankReason.EXTREME_LARGE, MAX_LIMIT * 2, MAX_LIMIT * 2, DEFAULT_SPACING, DEFAULT_THREAD)

    fun extremeSmall(): BlankResolution = settle(BlankReason.EXTREME_SMALL, MIN_LIMIT / 10, MIN_LIMIT / 10, DEFAULT_SPACING, DEFAULT_THREAD)

    private fun messageKeyFor(reason: BlankReason): String = when (reason) {
        BlankReason.NORMAL -> "hoopframeblank-normal"
        BlankReason.EMPTY_GROUND -> "hoopframeblank-empty-ground"
        BlankReason.ZERO_SPACING -> "hoopframeblank-zero-spacing"
        BlankReason.NEGATIVE_THREAD -> "hoopframeblank-negative-thread"
        BlankReason.ALL_NAN -> "hoopframeblank-all-nan"
        BlankReason.EXTREME_LARGE -> "hoopframeblank-extreme-large"
        BlankReason.EXTREME_SMALL -> "hoopframeblank-extreme-small"
    }

    private fun adviceKeyFor(reason: BlankReason): String = when (reason) {
        BlankReason.NORMAL -> "hoopframeblank-advice-none"
        BlankReason.EMPTY_GROUND -> "hoopframeblank-advice-set-ground"
        BlankReason.ZERO_SPACING -> "hoopframeblank-advice-set-spacing"
        BlankReason.NEGATIVE_THREAD -> "hoopframeblank-advice-set-thread"
        BlankReason.ALL_NAN -> "hoopframeblank-advice-refetch"
        BlankReason.EXTREME_LARGE -> "hoopframeblank-advice-shrink"
        BlankReason.EXTREME_SMALL -> "hoopframeblank-advice-enlarge"
    }

    private fun labelFor(reason: BlankReason): String = when (reason) {
        BlankReason.NORMAL -> "正常"
        BlankReason.EMPTY_GROUND -> "空绣地"
        BlankReason.ZERO_SPACING -> "零针距"
        BlankReason.NEGATIVE_THREAD -> "负线粗"
        BlankReason.ALL_NAN -> "参数全 NaN"
        BlankReason.EXTREME_LARGE -> "极巨超上限"
        BlankReason.EXTREME_SMALL -> "极微低于下限"
    }

    private fun markFor(reason: BlankReason): BlankMark = when (reason) {
        BlankReason.NORMAL -> BlankMark.NORMAL
        BlankReason.EMPTY_GROUND -> BlankMark.EMPTY_GROUND
        BlankReason.ZERO_SPACING -> BlankMark.ZERO_SPACING
        BlankReason.NEGATIVE_THREAD -> BlankMark.NEGATIVE_THREAD
        BlankReason.ALL_NAN -> BlankMark.ALL_NAN
        BlankReason.EXTREME_LARGE -> BlankMark.EXTREME_LARGE
        BlankReason.EXTREME_SMALL -> BlankMark.EXTREME_SMALL
    }

    /** 空白结论工厂：默认值落安全档，不抛异常。 */
    private fun blankResolution(reason: BlankReason): BlankResolution = BlankResolution(
        reason = reason,
        messageKey = "",
        adviceKey = "",
        recovered = false,
        caseLabel = labelFor(reason),
        rawWidthMm = 0.0,
        rawHeightMm = 0.0,
        rawSpacingMm = 0.0,
        rawThreadMm = 0.0,
        safeWidthMm = DEFAULT_GROUND,
        safeHeightMm = DEFAULT_GROUND,
        safeSpacingMm = DEFAULT_SPACING,
        safeThreadMm = DEFAULT_THREAD,
    )

    private data class Quad(
        val first: Double,
        val second: Double,
        val third: Double,
        val fourth: Double,
    )

    companion object {
        /** 极巨上限（毫米）：绣面/针距/线粗超过即夹紧。 */
        const val MAX_LIMIT = 100000.0

        /** 极微下限（毫米）：正数低于此值即抬起。 */
        const val MIN_LIMIT = 0.001

        /** 默认绣面边长（毫米），空绣地兜底用。 */
        const val DEFAULT_GROUND = 100.0

        /** 默认针距（毫米），零针距兜底用。 */
        const val DEFAULT_SPACING = 2.0

        /** 默认线粗（毫米），负线粗兜底用。 */
        const val DEFAULT_THREAD = 0.2
    }
}
