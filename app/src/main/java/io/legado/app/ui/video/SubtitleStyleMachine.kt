package io.legado.app.ui.video

import kotlin.math.roundToInt

/**
 * 字幕样式档纯函数裁决器（不接播放器实例、不碰 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕所有「档位组合 × 密度 × 对比比 → 下一态」的裁决收口在 [configure] /
 * [convert] / [reduce]：字号档映射基准 sp 再按密度换算像素；衬托档决定最小对比比；对比不足返回
 * 建议档而不静默应用；非法档位 / 非法颜色键 / 非法密度 / 非有限对比比一律拒绝；同一输入多次裁决
 * 必得同一结果（幂等）。接线层只翻译事件与执行上屏，不得自改状态。
 *
 * 〔纯净度承诺〕纯函数簇：无 IO、无随机、无可变全局、无平台依赖；色值只认规格色板键名，
 * 不在此自造 ARGB 色值。非法输入不抛异常，返回 [SubtitleStyleState.Rejected]。
 */
object SubtitleStyleMachine {

    /**
     * 纯函数归并：当前态 + 事件 → 下一态。
     *
     * 事件分发到 [configure] / [convert]；拒绝态从其保留的拒绝前组合继续裁决。
     * 本函数不抛任何异常。
     */
    fun reduce(state: SubtitleStyleState, event: SubtitleStyleEvent): SubtitleStyleState =
        when (event) {
            is SubtitleStyleEvent.Configure -> configure(
                fontName = event.fontName,
                backdropName = event.backdropName,
                colorToken = event.colorToken,
                density = event.density,
                measuredContrast = event.measuredContrast,
                previous = previousStyleOf(state),
            )
            is SubtitleStyleEvent.ConvertFontSize -> convert(event.font, event.density)
        }

    /**
     * 配置样式：依次校验字号档、衬托档、颜色键、密度、对比比；全部通过且对比达标返回
     * [SubtitleStyleState.StyleApplied]，对比不足返回 [SubtitleStyleState.InsufficientContrast]
     * （带建议、不静默应用）；任一非法返回 [SubtitleStyleState.Rejected] 并保留拒绝前组合。
     *
     * @param fontName 字号档名（见 [SubtitleFontTier]）
     * @param backdropName 衬托档名（见 [SubtitleBackdropTier]）
     * @param colorToken 规格色板键名（见 [SubtitleColorKey]）
     * @param density 屏幕密度，合法区间 `(0, 4]`
     * @param measuredContrast 接线层实测文字 / 底色对比比，须为非负有限值
     * @param previous 拒绝前生效组合；首屏无既有组合传 null
     */
    fun configure(
        fontName: String?,
        backdropName: String?,
        colorToken: String?,
        density: Double,
        measuredContrast: Double,
        previous: SubtitleStyle? = null,
    ): SubtitleStyleState {
        val font = SubtitleFontTier.byName(fontName)
            ?: return SubtitleStyleState.Rejected(
                StyleRejectReason.UnknownFontTier(fontName ?: ""),
                previous,
            )
        val backdrop = SubtitleBackdropTier.byName(backdropName)
            ?: return SubtitleStyleState.Rejected(
                StyleRejectReason.UnknownBackdropTier(backdropName ?: ""),
                previous,
            )
        val color = SubtitleColorKey.byToken(colorToken)
            ?: return SubtitleStyleState.Rejected(
                StyleRejectReason.IllegalColorKey(colorToken ?: ""),
                previous,
            )
        val densityError = densityError(density)
        if (densityError != null) {
            return SubtitleStyleState.Rejected(
                StyleRejectReason.IllegalDensity(density, densityError),
                previous,
            )
        }
        if (!measuredContrast.isFinite() || measuredContrast < 0.0) {
            return SubtitleStyleState.Rejected(
                StyleRejectReason.NonFiniteContrast(
                    measuredContrast,
                    "对比比须为非负有限值，收到 $measuredContrast",
                ),
                previous,
            )
        }

        val style = SubtitleStyle(font, backdrop, color)
        val pixelSizePx = toPixelSize(font, density)
        val required = requiredRatio(backdrop)
        return if (measuredContrast >= required) {
            SubtitleStyleState.StyleApplied(style, measuredContrast, pixelSizePx)
        } else {
            SubtitleStyleState.InsufficientContrast(
                style = style,
                measuredRatio = measuredContrast,
                requiredRatio = required,
                suggestion = suggest(style, measuredContrast, required),
            )
        }
    }

    /**
     * 仅字号换算：档位基准 sp × 密度四舍五入取整为像素字号；密度非法返回拒绝态（不携带既有组合）。
     */
    fun convert(font: SubtitleFontTier, density: Double): SubtitleStyleState {
        val densityError = densityError(density)
        if (densityError != null) {
            return SubtitleStyleState.Rejected(
                StyleRejectReason.IllegalDensity(density, densityError),
                null,
            )
        }
        return SubtitleStyleState.Converted(font, toPixelSize(font, density))
    }

    /**
     * 取衬托档对应的最小要求对比比：无衬托 4.5，半透明底 3.0，描边 3.0。
     * 阈值集中在 [SubtitleStylePolicy]，不在本函数散落魔法数。
     */
    fun requiredRatio(backdrop: SubtitleBackdropTier): Double = when (backdrop) {
        SubtitleBackdropTier.NONE -> SubtitleStylePolicy.MIN_CONTRAST_NONE
        SubtitleBackdropTier.SEMI_TRANSPARENT -> SubtitleStylePolicy.MIN_CONTRAST_SEMI
        SubtitleBackdropTier.OUTLINE -> SubtitleStylePolicy.MIN_CONTRAST_OUTLINE
    }

    /**
     * 颜色键是否在规格色板内；只认 [SubtitleColorKey] 登记的 token 键名，自造键名一律 false。
     */
    fun isValidColorKey(token: String?): Boolean =
        SubtitleColorKey.byToken(token) != null

    /** 密度校验：合法返回 null；非法返回可读原因说明。 */
    private fun densityError(density: Double): String? = when {
        !density.isFinite() -> "密度须为有限值，收到 $density"
        density <= SubtitleStylePolicy.DENSITY_MIN_EXCLUSIVE ->
            "密度须大于 0，收到 $density"
        density > SubtitleStylePolicy.DENSITY_MAX_INCLUSIVE ->
            "密度须不超过 ${SubtitleStylePolicy.DENSITY_MAX_INCLUSIVE}，收到 $density"
        else -> null
    }

    /** sp × 密度四舍五入取整为像素字号；密度已由调用方校验合法。 */
    private fun toPixelSize(font: SubtitleFontTier, density: Double): Int =
        (font.baseSp * density).roundToInt()

    /**
     * 生成对比不足建议：优先换到对比门槛更低 / 更稳妥的衬托档，字号未到最大档时同时建议升一档；
     * 建议只作提示，不替用户改既有样式。
     */
    private fun suggest(
        style: SubtitleStyle,
        measured: Double,
        required: Double,
    ): ContrastSuggestion {
        val betterBackdrop = when (style.backdrop) {
            SubtitleBackdropTier.NONE -> SubtitleBackdropTier.SEMI_TRANSPARENT
            SubtitleBackdropTier.SEMI_TRANSPARENT -> SubtitleBackdropTier.OUTLINE
            SubtitleBackdropTier.OUTLINE -> SubtitleBackdropTier.SEMI_TRANSPARENT
        }
        val biggerFont = SubtitleFontTier.nextLarger(style.font)
        val note = buildString {
            append("实测对比比 ").append(measured)
            append(" 低于要求 ").append(required)
            append("；建议衬托档 ").append(betterBackdrop.name)
            if (biggerFont != null) append(" 或放大字号至 ").append(biggerFont.name)
        }
        return ContrastSuggestion(betterBackdrop, biggerFont, note)
    }

    /** 取当前态内生效组合：拒绝态回退保留的拒绝前组合；换算完成态无组合返回 null。 */
    private fun previousStyleOf(state: SubtitleStyleState?): SubtitleStyle? = when (state) {
        is SubtitleStyleState.StyleApplied -> state.style
        is SubtitleStyleState.InsufficientContrast -> state.style
        is SubtitleStyleState.Rejected -> state.previous
        is SubtitleStyleState.Converted -> null
        null -> null
    }
}
