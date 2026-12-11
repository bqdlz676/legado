package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.max

/**
 * 页眉 / 页脚装饰分隔线（patch233 · H7；patch245 补像素口径）。
 *
 * 背景对照：旧横排壳 `PageView.upStyle()` 里 `vwTopDivider` / `vwBottomDivider`
 * 两条色条——可见性 `llHeader.isGone || !showHeaderLine` /
 * `llFooter.isGone || !showFooterLine`，颜色取 `ReadTipConfig.tipDividerColor`。
 * ink 壳此前只画六槽文字、无任何装饰线；本件按冻结契约补齐这两条线，
 * 开关与颜色随用户设置走，线只落在页眉文字行下方 / 页脚文字行上方，不压字、不整屏覆盖。
 *
 * 分工：
 *  - [InkChromeDividers.spec] 是纯函数（纯 JVM 可测）：配置开关 + 行可见性 + 分隔线色
 *    归一为 [ChromeDividerSpec]；本件不读 `ReadBookConfig` / `ReadTipConfig`，不存第二份真值。
 *  - [InkChromeDivider] 只按 spec 画线：`colorArgb == 0` 时由 `InkTokens.textSecondary`
 *    派生低透明线色（约 0x33 alpha），非 0 时直接用传入 ARGB。
 *  - 本件不消费手势：无 `pointerInput` / `clickable`，不拦截翻页点击。
 *
 * patch245 像素口径（纯函数在本文件顶层，可纯 JVM 单测）：
 *  - [safeThicknessPx]：任何 density（含低密度 0.75、异常 ≤0）下描边 ≥1px，
 *    高密度按密度等比放大，不被压成固定 1px；
 *  - [clampLineY]：线 y 越界夹回行内 `[0, size.height]`，不画到正文区 / 屏外；
 *  - [shouldDrawLine]：开关开且线色 alpha 非 0 才发起 `drawLine`，透明色不白画一次。
 */

/** 分隔线厚度（dp）。hairline 层级，固定 1dp。 */
const val LINE_THICKNESS_DP: Float = 1f

/** 分隔线左右内缩（dp），与六槽文字行横向内缩对齐。 */
const val LINE_HORIZONTAL_INSET_DP: Float = 16f

/**
 * 页眉线纵向偏移（dp）：距顶部安全区 + 文字行高量级。
 * 页眉文字行（12sp 字号 + 上下 6dp 竖向内缩）行底约 28dp，48dp 把线稳稳压在文字行下方。
 */
const val HEADER_LINE_INSET_DP: Float = 48f

/**
 * 页脚线纵向偏移（dp）：距底部安全区 + 文字行高量级，与页眉线对称。
 */
const val FOOTER_LINE_INSET_DP: Float = 48f

/** 默认线色派生透明度：textSecondary 叠 0x33（≈20% alpha）低透明。 */
private const val DEFAULT_LINE_ALPHA: Int = 0x33

/**
 * 装饰线规格（冻结契约，字段名 / 顺序不可改）。
 *
 * @property headerLineVisible 页眉下分隔线是否可见：配置 `showHeaderLine` ∧ 页眉行可见。
 * @property footerLineVisible 页脚上分隔线是否可见：配置 `showFooterLine` ∧ 页脚行可见。
 * @property colorArgb 线色 ARGB；`0` 表示默认——由 `InkTokens.textSecondary` 派生低透明线色。
 * @property thicknessDp 线宽（dp），默认 1dp。
 * @property horizontalInsetDp 左右内缩（dp），默认 16dp。
 */
data class ChromeDividerSpec(
    val headerLineVisible: Boolean = false,
    val footerLineVisible: Boolean = false,
    val colorArgb: Int = 0,
    val thicknessDp: Float = 1f,
    val horizontalInsetDp: Float = 16f,
)

/** 分隔线规格装配（纯函数，可纯 JVM 单测）。 */
object InkChromeDividers {

    /**
     * 从配置开关与行可见性归一 [ChromeDividerSpec]。
     *
     * @param showHeaderLine 旧壳 `ReadBookConfig.showHeaderLine`（页眉下分隔线开关）。
     * @param showFooterLine 旧壳 `ReadBookConfig.showFooterLine`（页脚上分隔线开关）。
     * @param tipDividerColor `ReadTipConfig.tipDividerColor`：`-1` 或 `0` 表示默认
     * （归一为 `colorArgb = 0`，由 Composable 派生低透明 secondary 线色）；其它值本身即 ARGB 原样透传。
     * @param headerVisible 页眉整行当前是否可见（模式判定 ∧ 槽内容判定后的结果）。
     * @param footerVisible 页脚整行当前是否可见。
     */
    fun spec(
        showHeaderLine: Boolean,
        showFooterLine: Boolean,
        tipDividerColor: Int,
        headerVisible: Boolean,
        footerVisible: Boolean,
    ): ChromeDividerSpec = ChromeDividerSpec(
        headerLineVisible = showHeaderLine && headerVisible,
        footerLineVisible = showFooterLine && footerVisible,
        colorArgb = if (tipDividerColor == -1 || tipDividerColor == 0) 0 else tipDividerColor,
        thicknessDp = LINE_THICKNESS_DP,
        horizontalInsetDp = LINE_HORIZONTAL_INSET_DP,
    )
}

/**
 * 装饰线厚度 dp → 安全像素宽度（纯函数，可纯 JVM 单测）。
 *
 * 口径：`max(1f, thicknessDp × density)`。`thicknessDp <= 0` 或 `density <= 0`
 * （未初始化 / 异常输入）兜底返回 `1f`（hairline）：不画 0 宽 / 负宽线，也不因非法输入崩。
 * 高密度下按 density 等比放大，1dp@3x 仍 = 3px，不被压成固定 1px。
 *
 * @param thicknessDp 线厚 dp（默认契约 1dp）。
 * @param density 屏幕密度；≤0 时按 hairline 1px 兜底。
 */
internal fun safeThicknessPx(thicknessDp: Float, density: Float): Float {
    if (thicknessDp <= 0f || density <= 0f) return 1f
    return max(1f, thicknessDp * density)
}

/**
 * 装饰线纵向位置 px 越界夹回（纯函数，可纯 JVM 单测）。
 *
 * 把 `yPx` 夹到 `[minPx, maxPx]` 行内区间，避免线画到正文区 / 屏外；
 * `maxPx < minPx`（区间倒置，非法）时返回 `minPx`，不抛异常。
 *
 * @param yPx 待夹回的线位 px。
 * @param minPx 区间下界 px（页眉 / 页脚线均传 0f）。
 * @param maxPx 区间上界 px（Canvas 高度 `size.height`）。
 */
internal fun clampLineY(yPx: Float, minPx: Float, maxPx: Float): Float {
    if (maxPx < minPx) return minPx
    return yPx.coerceIn(minPx, maxPx)
}

/**
 * 某一条装饰线是否值得发起绘制调用（纯函数，可纯 JVM 单测）。
 *
 * 两个条件同时成立才画：
 *  1. 对应开关开：`isHeader = true` 看 [ChromeDividerSpec.headerLineVisible]，
 *     否则看 [ChromeDividerSpec.footerLineVisible]；
 *  2. 线色 alpha 非 0：`colorArgb ushr 24 != 0`。
 *
 * 哨兵口径：`colorArgb == 0` 是「默认派生色」（Composable 派生低透明 secondary 线色），
 * 不按全透明剔除；显式配置了 alpha = 0 的透明色（如 `0x00RRGGBB`）才跳过，省一次 `drawLine`。
 *
 * @param spec 分隔线规格。
 * @param isHeader `true` 判页眉线，`false` 判页脚线。
 */
internal fun shouldDrawLine(spec: ChromeDividerSpec, isHeader: Boolean): Boolean {
    val switchOn = if (isHeader) spec.headerLineVisible else spec.footerLineVisible
    if (!switchOn) return false
    if (spec.colorArgb == 0) return true
    return (spec.colorArgb ushr 24) != 0
}

/**
 * 按 [spec] 绘制页眉 / 页脚分隔线。
 *
 * 几何：`Canvas` 充满给定 `modifier`；页眉线 y = `HEADER_LINE_INSET_DP`（距顶），
 * 页脚线 y = 容器高 − `FOOTER_LINE_INSET_DP`（距底）；线两端各内缩
 * `horizontalInsetDp`，不顶屏幕边。两条线分别落在页眉文字行下方 / 页脚文字行上方，
 * 与文字行不重叠。
 *
 * 空态：页眉、页脚线都不可见时本件直接返回，不挂 `Canvas`、不读密度、不产生任何绘制调用。
 * 画线前逐线过 [shouldDrawLine]；线宽走 [safeThicknessPx]；线 y 经 [clampLineY] 夹回行内。
 *
 * 端头口径（R1 / D25）：本线是贴满内容宽的水平分隔线（两端在 `horizontalInsetDp`
 * 内缩处 / 裁剪边界收口），`drawLine` 不传 `cap`，走默认 Butt（平口）端头即为正确端头；
 * 补 Round 反而会在两端各伸出半线宽。若将来改内缩短线 / 虚线，须显式传 `cap` 并复核
 * 端头伸出量，不要按「缺 cap」误判为缺陷。
 */
@Composable
fun InkChromeDivider(
    spec: ChromeDividerSpec,
    modifier: Modifier = Modifier,
    headerLineYDp: Float = HEADER_LINE_INSET_DP,
    footerLineYDp: Float = FOOTER_LINE_INSET_DP,
) {
    if (!spec.headerLineVisible && !spec.footerLineVisible) return

    val lineColor = if (spec.colorArgb == 0) {
        InkTokens.textSecondary.copy(alpha = DEFAULT_LINE_ALPHA / 255f)
    } else {
        Color(spec.colorArgb)
    }
    val density = LocalDensity.current
    val insetPx = with(density) { spec.horizontalInsetDp.dp.toPx() }
    val thicknessPx = safeThicknessPx(spec.thicknessDp, density.density)
    val headerYpx = with(density) { headerLineYDp.dp.toPx() }
    val footerYpx = with(density) { footerLineYDp.dp.toPx() }

    Canvas(modifier = modifier) {
        val startX = insetPx
        val endX = size.width - insetPx
        if (shouldDrawLine(spec, isHeader = true)) {
            val y = clampLineY(headerYpx, 0f, size.height)
            drawLine(
                color = lineColor,
                start = Offset(startX, y),
                end = Offset(endX, y),
                strokeWidth = thicknessPx,
            )
        }
        if (shouldDrawLine(spec, isHeader = false)) {
            val y = clampLineY(size.height - footerYpx, 0f, size.height)
            drawLine(
                color = lineColor,
                start = Offset(startX, y),
                end = Offset(endX, y),
                strokeWidth = thicknessPx,
            )
        }
    }
}
