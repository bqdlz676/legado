package io.legado.app.core.render

/**
 * 行距字号联动换算器（纯函数、确定性；零 Android / ui 依赖）。
 *
 * 〔职责〕给定 [LineHeightRequest]（字号 + 行距倍数），输出 [LineHeightState] 三态之一：
 * 已换算（单行高 = 字号 × 倍数，无夹取）、已夹取（字号 / 倍数越区间夹取、单行高超上限反推夹取
 * 倍数，原值与生效值逐项带回）、拒绝（字号或倍数非正、非有限值，带原因码）。本件不读字形度量、
 * 不折行、不分页、不读写设置持久化；真实字形宽度与 sp→px 密度换算由接线层度量端口回填。
 *
 * 〔判定顺序〕有限值闸 → 非正闸 → 字号区间夹取 → 倍数区间夹取 → 行高上限反推 → 汇总状态与
 * 重排提示。任一非法维度落封闭 sealed 分支，不抛裸异常、不补默认字号 / 倍数。
 *
 * 〔幂等口径〕纯函数：同一 [LineHeightRequest] 与同一配置重复换算，状态、字段与事件序列逐项
 * 相等；不依赖调用次序、不保留跨请求可变状态、不依赖哈希序（夹取集合按固定维度判定，不遍历
 * 哈希表）。
 */
object LineHeightResolver {

    /**
     * 换算规格：字号区间、倍数区间、最大行高、浮点容差集中一处注入，阈值边界见
     * [LineHeightThresholds]；接线层可按页面口径覆盖，缺省走 [Default]。
     *
     * @property fontMin 字号下限；低于此值夹取到本档。
     * @property fontMax 字号上限；高于此值夹取到本档。
     * @property ratioMin 倍数下限；低于此值夹取到本档。
     * @property ratioMax 倍数上限；高于此值夹取到本档。
     * @property maxLineHeight 单行高度上限；超出反推夹取倍数。
     * @property epsilon 浮点比较容差，避免「恰好等于边界」被误判夹取。
     */
    data class ResolveConfig(
        val fontMin: Float = LineHeightThresholds.FONT_SIZE_MIN,
        val fontMax: Float = LineHeightThresholds.FONT_SIZE_MAX,
        val ratioMin: Float = LineHeightThresholds.RATIO_MIN,
        val ratioMax: Float = LineHeightThresholds.RATIO_MAX,
        val maxLineHeight: Float = LineHeightThresholds.MAX_LINE_HEIGHT,
        val epsilon: Float = LineHeightThresholds.EPSILON,
    ) {
        companion object {
            /** 默认规格：字号 10..24、倍数 1.0..3.0、单行高上限 48、容差 1e-6。 */
            val Default: ResolveConfig = ResolveConfig()
        }
    }

    /**
     * 换算结果：最终状态 + 按序记录的事件序列；事件供接线层追溯判定路径，不参与几何计算。
     *
     * @property state 三态互斥换算结果。
     * @property events 事件序列，末条恒为 [LineHeightEvent.DecisionRecorded]。
     */
    data class ResolveOutcome(
        val state: LineHeightState,
        val events: List<LineHeightEvent>,
    )

    /**
     * 换算便捷入口：只取最终状态；需要判定路径事件时走 [resolveWithEvents]。
     *
     * @param request 字号 + 倍数请求。
     * @param config 换算规格，缺省走 [ResolveConfig.Default]。
     * @return 三态互斥换算结果。
     */
    fun resolve(
        request: LineHeightRequest,
        config: ResolveConfig = ResolveConfig.Default,
    ): LineHeightState = resolveWithEvents(request, config).state

    /**
     * 换算全量入口：返回状态与事件序列；纯函数，重复调用结果逐项相等。
     *
     * @param request 字号 + 倍数请求。
     * @param config 换算规格。
     */
    fun resolveWithEvents(
        request: LineHeightRequest,
        config: ResolveConfig = ResolveConfig.Default,
    ): ResolveOutcome {
        val events = mutableListOf<LineHeightEvent>()
        events += LineHeightEvent.RequestReceived(request)

        // 有限值闸：NaN / ±Inf 无法参与乘法，等价于越出合法域，先于非正判定拦下。
        if (!request.fontSize.isFinite()) {
            return reject(
                events,
                "字号为 ${request.fontSize}（非有限值）；须上层回传有限正字号",
                LineHeightRejectReason.FONT_SIZE_NOT_FINITE,
            )
        }
        if (!request.lineRatio.isFinite()) {
            return reject(
                events,
                "倍数为 ${request.lineRatio}（非有限值）；须上层回传有限正倍数",
                LineHeightRejectReason.RATIO_NOT_FINITE,
            )
        }
        // 非正闸：字号 / 倍数 ≤ 0 几何非法，不回退默认值。
        if (request.fontSize <= 0f) {
            return reject(
                events,
                "字号为 ${request.fontSize}（非正）；须上层回传 > 0 的字号",
                LineHeightRejectReason.FONT_SIZE_NON_POSITIVE,
            )
        }
        if (request.lineRatio <= 0f) {
            return reject(
                events,
                "倍数为 ${request.lineRatio}（非正）；须上层回传 > 0 的倍数",
                LineHeightRejectReason.RATIO_NON_POSITIVE,
            )
        }
        events += LineHeightEvent.ValidityChecked(true, null)

        val flags = mutableSetOf<ClampFlag>()

        // 字号区间夹取：低于下限压到 fontMin，高于上限压到 fontMax；原值随结果带回。
        var effectiveFont = request.fontSize
        if (request.fontSize < config.fontMin - config.epsilon) {
            effectiveFont = config.fontMin
            flags += ClampFlag.FONT_SIZE_LOWER
            events += LineHeightEvent.FontSizeClamped(
                original = request.fontSize,
                effective = effectiveFont,
                flag = ClampFlag.FONT_SIZE_LOWER,
            )
        } else if (request.fontSize > config.fontMax + config.epsilon) {
            effectiveFont = config.fontMax
            flags += ClampFlag.FONT_SIZE_UPPER
            events += LineHeightEvent.FontSizeClamped(
                original = request.fontSize,
                effective = effectiveFont,
                flag = ClampFlag.FONT_SIZE_UPPER,
            )
        }

        // 倍数区间夹取：口径同字号，先按区间落位，再交给行高上限反推。
        var effectiveRatio = request.lineRatio
        if (request.lineRatio < config.ratioMin - config.epsilon) {
            effectiveRatio = config.ratioMin
            flags += ClampFlag.RATIO_LOWER
            events += LineHeightEvent.RatioClamped(
                original = request.lineRatio,
                effective = effectiveRatio,
                flag = ClampFlag.RATIO_LOWER,
            )
        } else if (request.lineRatio > config.ratioMax + config.epsilon) {
            effectiveRatio = config.ratioMax
            flags += ClampFlag.RATIO_UPPER
            events += LineHeightEvent.RatioClamped(
                original = request.lineRatio,
                effective = effectiveRatio,
                flag = ClampFlag.RATIO_UPPER,
            )
        }

        // 行高上限闸：单行高 = 生效字号 × 生效倍数；超上限时反推倍数 = 上限 / 生效字号，
        // 压到行高压线，不抬字号、不静默放行超高行高。乘法按 Double 计算并三位小数取整，
        // 规避 Float32 残差（如 18×1.8=32.3999977）越过 1e-6 容差被误判。
        var lineHeight = roundHeight(effectiveFont.toDouble() * effectiveRatio.toDouble())
        if (lineHeight > config.maxLineHeight + config.epsilon) {
            val originalHeight = lineHeight
            effectiveRatio = config.maxLineHeight / effectiveFont
            lineHeight = config.maxLineHeight.toDouble()
            flags += ClampFlag.LINE_HEIGHT_CAP
            events += LineHeightEvent.LineHeightCapped(
                originalHeight = originalHeight.toFloat(),
                cappedHeight = lineHeight.toFloat(),
            )
        }

        val fontAdjusted = flags.any { it == ClampFlag.FONT_SIZE_LOWER || it == ClampFlag.FONT_SIZE_UPPER }
        val ratioAdjusted = flags.any {
            it == ClampFlag.RATIO_LOWER || it == ClampFlag.RATIO_UPPER || it == ClampFlag.LINE_HEIGHT_CAP
        }
        val relayout = when {
            fontAdjusted && ratioAdjusted -> RelayoutSignal.BOTH_ADJUSTED
            fontAdjusted -> RelayoutSignal.FONT_ADJUSTED
            ratioAdjusted -> RelayoutSignal.LINE_RATIO_ADJUSTED
            else -> RelayoutSignal.NONE
        }

        val state: LineHeightState = if (flags.isEmpty()) {
            LineHeightState.Converted(
                fontSize = effectiveFont,
                lineRatio = effectiveRatio,
                lineHeight = lineHeight,
                relayout = relayout,
            )
        } else {
            LineHeightState.Clamped(
                originalFontSize = request.fontSize,
                effectiveFontSize = effectiveFont,
                originalRatio = request.lineRatio,
                effectiveRatio = effectiveRatio,
                lineHeight = lineHeight,
                flags = flags.toSet(),
                relayout = relayout,
                reason = buildClampReason(request.fontSize, effectiveFont, request.lineRatio, effectiveRatio, flags),
            )
        }
        events += LineHeightEvent.DecisionRecorded(state)
        return ResolveOutcome(state, events)
    }

    /** 行高按 Double 乘积三位小数取整；结果保留 Double，不经 Float32 回写，压住乘法与回写双重残差。 */
    private fun roundHeight(value: Double): Double =
        kotlin.math.round(value * 1000.0) / 1000.0

    /**
     * 汇总夹取成因短句：逐维度带回原值与边界值，供排障与接线层读；不在此做任何夹取计算。
     */
    private fun buildClampReason(
        originalFont: Float,
        effectiveFont: Float,
        originalRatio: Float,
        effectiveRatio: Float,
        flags: Set<ClampFlag>,
    ): String {
        val parts = mutableListOf<String>()
        if (ClampFlag.FONT_SIZE_LOWER in flags) {
            parts += "字号 $originalFont 低于下限，夹取到 $effectiveFont"
        }
        if (ClampFlag.FONT_SIZE_UPPER in flags) {
            parts += "字号 $originalFont 高于上限，夹取到 $effectiveFont"
        }
        if (ClampFlag.RATIO_LOWER in flags) {
            parts += "倍数 $originalRatio 低于下限，夹取到 $effectiveRatio"
        }
        if (ClampFlag.RATIO_UPPER in flags) {
            parts += "倍数 $originalRatio 高于上限，夹取到 $effectiveRatio"
        }
        if (ClampFlag.LINE_HEIGHT_CAP in flags) {
            parts += "单行高超上限，反推倍数夹取到 $effectiveRatio"
        }
        return parts.joinToString("；")
    }

    /** 落拒绝分支：追加有效性事件与结论事件，返回封闭结果；不补默认值。 */
    private fun reject(
        events: MutableList<LineHeightEvent>,
        reason: String,
        reasonCode: LineHeightRejectReason,
    ): ResolveOutcome {
        events += LineHeightEvent.ValidityChecked(false, reason)
        val state = LineHeightState.Rejected(reason = reason, reasonCode = reasonCode)
        events += LineHeightEvent.DecisionRecorded(state)
        return ResolveOutcome(state, events)
    }
}
