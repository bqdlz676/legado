package io.legado.app.ui.video

import kotlin.math.min

/**
 * 字幕背景条 / 描边尺寸适配纯函数簇（无 Android、无协程、无 IO、无可变全局）。
 *
 * 〔为什么需要本文件〕所有「字号 sp × 行数 × 可用宽高 × 安全区 × 描边开关 → 背景条度量 /
 * 文本可用区矩形 / 拒绝态」的几何裁决收口在 [fit]；阈值集中在 [SubtitleBackdropPolicy]，
 * 不在本件散落魔法数。非法输入不抛异常，返回 [SubtitleBackdropState.Rejected]；同一输入多次
 * 裁决必得同一结果（幂等）。
 *
 * 〔纯净度承诺〕纯 Kotlin：不接播放器实例、不碰平台类型、不读时钟、不做 IO；单位口径见
 * [SubtitleBackdropState] KDoc。
 */
object SubtitleBackdropFitter {

    /**
     * 按字号算单行行高：行高 = 字号 × [SubtitleBackdropPolicy.LINE_SPACING_RATIO]。
     *
     * @param fontSp 字号 sp（调用方应已通过 [fit] 的字号校验；本函数不重复拒绝）
     * @return 单行行高（同布局单位）
     */
    fun lineHeight(fontSp: Double): Double =
        fontSp * SubtitleBackdropPolicy.LINE_SPACING_RATIO

    /**
     * 适配入口：校验六类边界，通过后算出背景条内边距、描边宽、圆角与文本可用区矩形。
     *
     * 校验顺序：字号非正 → 行数 0 → 可用区非正 → 安全区大于可用区 → 字号越界 → 描边超内边距；
     * 描边与内边距叠加后文本可用区为负时，先向内边距下限收缩并记入 [SubtitleBackdropState.Fitted.shrinkNote]，
     * 收缩到下限仍放不下则按可用区拒绝。
     *
     * @param fontSp 字号 sp，合法区间 [SubtitleBackdropPolicy.FONT_SP_MIN]…[SubtitleBackdropPolicy.FONT_SP_MAX]
     * @param lineCount 上屏行数，须为正整数
     * @param usableWidth 可用区水平宽度（同布局单位，须为正有限值）
     * @param usableHeight 可用区纵向高度（同布局单位，须为正有限值）
     * @param safeArea 安全区内边距；四边之和不得超过可用区对应方向
     * @param outlineEnabled 是否开启文字外缘描边
     * @param strokeOverride 注入的实测描边宽；null 时按 [SubtitleBackdropPolicy.STROKE_RATIO] 派生；
     *        描边关闭时本参数被忽略，描边宽恒为 0
     */
    fun fit(
        fontSp: Double,
        lineCount: Int,
        usableWidth: Double,
        usableHeight: Double,
        safeArea: SubtitleBackdropSafeArea,
        outlineEnabled: Boolean,
        strokeOverride: Double? = null,
    ): SubtitleBackdropState {
        val sizeError = sizeError(fontSp)
        if (sizeError != null) {
            return SubtitleBackdropState.Rejected(
                SubtitleBackdropRejectReason.IllegalFontSize(fontSp, sizeError),
            )
        }
        if (lineCount <= 0) {
            return SubtitleBackdropState.Rejected(
                SubtitleBackdropRejectReason.IllegalLineCount(
                    lineCount,
                    "行数须为正整数，收到 $lineCount",
                ),
            )
        }
        val areaError = areaError(usableWidth, usableHeight)
        if (areaError != null) {
            return SubtitleBackdropState.Rejected(
                SubtitleBackdropRejectReason.IllegalUsableArea(
                    usableWidth,
                    usableHeight,
                    areaError,
                ),
            )
        }
        val safeError = safeAreaError(safeArea, usableWidth, usableHeight)
        if (safeError != null) {
            return SubtitleBackdropState.Rejected(
                SubtitleBackdropRejectReason.SafeAreaExceedsUsable(
                    safeArea,
                    usableWidth,
                    usableHeight,
                    safeError,
                ),
            )
        }
        if (fontSp < SubtitleBackdropPolicy.FONT_SP_MIN ||
            fontSp > SubtitleBackdropPolicy.FONT_SP_MAX
        ) {
            return SubtitleBackdropState.Rejected(
                SubtitleBackdropRejectReason.FontOutOfRange(
                    fontSp,
                    "字号须落在 ${SubtitleBackdropPolicy.FONT_SP_MIN}…" +
                        "${SubtitleBackdropPolicy.FONT_SP_MAX}sp，收到 $fontSp",
                ),
            )
        }

        val stroke = when {
            !outlineEnabled -> 0.0
            strokeOverride != null -> strokeOverride
            else -> fontSp * SubtitleBackdropPolicy.STROKE_RATIO
        }
        val basePadX = fontSp * SubtitleBackdropPolicy.PAD_RATIO_X
        val basePadY = fontSp * SubtitleBackdropPolicy.PAD_RATIO_Y

        if (outlineEnabled && stroke > basePadY) {
            return SubtitleBackdropState.Rejected(
                SubtitleBackdropRejectReason.OutlineStrokeOverPad(
                    stroke,
                    basePadY,
                    "描边宽 $stroke 超过纵向内边距 $basePadY，描边将压过字面或溢出背景条",
                ),
            )
        }

        val innerWidth = usableWidth - safeArea.left - safeArea.right
        val innerHeight = usableHeight - safeArea.top - safeArea.bottom

        var padX = basePadX
        var padY = basePadY
        var shrunkPad = false
        var shrinkNote: String? = null

        val maxPadX = innerWidth / 2.0 - stroke
        val maxPadY = innerHeight / 2.0 - stroke
        if (maxPadX < SubtitleBackdropPolicy.PAD_FLOOR ||
            maxPadY < SubtitleBackdropPolicy.PAD_FLOOR
        ) {
            return SubtitleBackdropState.Rejected(
                SubtitleBackdropRejectReason.IllegalUsableArea(
                    usableWidth,
                    usableHeight,
                    "描边与内边距叠加后可用区非正：横向余量 $maxPadX，纵向余量 $maxPadY，" +
                        "均低于内边距下限 ${SubtitleBackdropPolicy.PAD_FLOOR}",
                ),
            )
        }
        if (basePadX > maxPadX || basePadY > maxPadY) {
            padX = min(basePadX, maxPadX)
            padY = min(basePadY, maxPadY)
            shrunkPad = true
            shrinkNote = buildString {
                append("可用区偏窄，内边距由基准 ")
                append("横 $basePadX / 纵 $basePadY ")
                append("收缩至横 $padX / 纵 $padY；")
                if (basePadX > maxPadX) append("横向 ")
                if (basePadY > maxPadY) append("纵向 ")
                append("贴内边距下限与描边余量")
            }
        }

        val overlayX = padX * 2.0 + stroke * 2.0
        val overlayY = padY * 2.0 + stroke * 2.0
        val textWidth = innerWidth - overlayX
        val textHeight = innerHeight - overlayY
        if (textWidth < 0.0 || textHeight < 0.0) {
            return SubtitleBackdropState.Rejected(
                SubtitleBackdropRejectReason.IllegalUsableArea(
                    usableWidth,
                    usableHeight,
                    "叠加后文本可用区非负校验失败：宽 $textWidth，高 $textHeight",
                ),
            )
        }

        val cornerRadius = min(
            SubtitleBackdropPolicy.RADIUS_MAX,
            fontSp * SubtitleBackdropPolicy.RADIUS_RATIO,
        )
        val metrics = SubtitleBackdropMetrics(
            padHorizontal = padX,
            padVertical = padY,
            strokeWidth = stroke,
            cornerRadius = cornerRadius,
        )
        val rect = SubtitleBackdropRect(
            x = safeArea.left + padX + stroke,
            y = safeArea.top + padY + stroke,
            width = textWidth,
            height = textHeight,
        )
        return SubtitleBackdropState.Fitted(
            fontSp = fontSp,
            lineCount = lineCount,
            metrics = metrics,
            textRect = rect,
            shrunkPad = shrunkPad,
            shrinkNote = shrinkNote,
        )
    }

    /** 字号校验：合法返回 null；非法返回可读原因说明。 */
    private fun sizeError(fontSp: Double): String? = when {
        !fontSp.isFinite() -> "字号须为有限值，收到 $fontSp"
        fontSp <= 0.0 -> "字号须大于 0，收到 $fontSp"
        else -> null
    }

    /** 可用区校验：合法返回 null；非法返回可读原因说明。 */
    private fun areaError(width: Double, height: Double): String? = when {
        !width.isFinite() || !height.isFinite() ->
            "可用区宽高须为有限值，收到 宽 $width / 高 $height"
        width <= 0.0 || height <= 0.0 ->
            "可用区宽高须为正值，收到 宽 $width / 高 $height"
        else -> null
    }

    /** 安全区校验：合法返回 null；越界或含负值返回可读原因说明。 */
    private fun safeAreaError(
        safeArea: SubtitleBackdropSafeArea,
        usableWidth: Double,
        usableHeight: Double,
    ): String? {
        val negative = listOf(safeArea.left, safeArea.top, safeArea.right, safeArea.bottom)
            .any { !it.isFinite() || it < 0.0 }
        if (negative) {
            return "安全区内边距须为非负有限值，收到 $safeArea"
        }
        if (safeArea.left + safeArea.right > usableWidth) {
            return "横向安全区 ${safeArea.left + safeArea.right} 超过可用宽 $usableWidth"
        }
        if (safeArea.top + safeArea.bottom > usableHeight) {
            return "纵向安全区 ${safeArea.top + safeArea.bottom} 超过可用高 $usableHeight"
        }
        return null
    }
}
