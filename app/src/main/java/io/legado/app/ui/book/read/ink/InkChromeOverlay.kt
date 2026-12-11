package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkChromeTextWidth

/**
 * 页眉 / 页脚六槽对位浮层（patch233：六槽 + 占位符真替换；S1：槽文本样式与溢出，H4/H5/H6；
 * H13：空态 / 异常态收口，浮层这一层能修的全部落在此件）。
 *
 * 结构：顶部一行 左 / 中 / 右 三槽（等宽三列，左右贴边、中间居中）；底部一行同构三槽。
 * 槽位文本由 [ChromeSlotTexts] 给出（`ReadTipConfig` 六槽配置 + `ReaderInfoTemplate`
 * 占位符真替换后的结果），本件只做排版对位，不读 ReadBook / 不读配置、不自存第二份真值。
 *
 * 空态口径（H13）：
 *  - 三槽全空 / 单槽空 / 槽内只有空格：空槽照常占 1/3 列位，但不落字、不画背景；
 *  - 整行三槽全空（含纯空白）时不进入 [Row]，不留一条只占上下边距的空白行压正文；
 *  - 三槽之间不拼显式空格文本，槽文本原样上屏（模板首尾空格已由 `InkChromeSix.renderTemplate`
 *    `trim()`，浮层不二次加空格）。
 *
 * 样式（S1）：
 *  - 字号 / 颜色由 [textStyle] 传入：字号取 `fontSizeSp.sp`；颜色 `colorArgb == 0` 回退
 *    `InkTokens.textSecondary`（主题色 token，暗色保底），非 0 用 `Color(colorArgb)` 原色；
 *  - 单行约束：`maxLines` 至少 1，`softWrap = false`，超长单行省略号收尾（或 Clip），
 *    绝不换行压正文；极窄屏下文本在各自 1/3 槽宽内截断，不向邻槽溢出、不把 Row 撑高。
 *  - 行边距：页眉行用 [headerPadding] 四向 dp，页脚行用 [footerPadding] 四向 dp。
 *
 * 宽度预截断（W19 接线）：[slotWidthsDp] 缺省 `emptyList()` 时整条预截断路径不触发，
 * 渲染仍由 `BasicText` + `TextOverflow.Ellipsis` 自行兜底，行为与接线前逐字节等价；
 * 非空时按六槽序号（页眉左 / 中 / 右 0/1/2，页脚左 / 中 / 右 3/4/5）取各槽可用宽 dp，
 * 先经 [InkChromeLayout.slotWidthEm] 折算 em，交 `InkChromeTextWidth.truncateToWidth`
 * 在 Compose 测量前落 code point 边界预截断，再把结果串上屏。[fontScale] 为系统字体
 * 缩放倍率（sp→px 先乘该倍率）；默认 1f，与 dp 同尺口径一致，偏差说明见 `行为规格.md`。
 */
@Composable
fun InkChromeOverlay(
    slots: ChromeSlotTexts,
    modifier: Modifier = Modifier,
    textStyle: ChromeTextStyle = ChromeTextStyle(),
    headerPadding: ChromeRowPadding = ChromeRowPadding(),
    footerPadding: ChromeRowPadding = ChromeRowPadding(),
    slotWidthsDp: List<Float> = emptyList(),
    fontScale: Float = 1f,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        if (InkChromeLayout.needsRow(
                left = slots.headerLeft,
                middle = slots.headerMiddle,
                right = slots.headerRight,
                upstreamVisible = slots.headerVisible,
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    // a11y：整行挂合并描述（不 clearAndSet，子槽既有文本语义保留）；
                    // 三槽全空时描述为 null，且 needsRow 已裁决不进入本 Row。
                    .semantics { contentDescription = headerDescription(slots) }
                    .padding(
                        PaddingValues(
                            start = headerPadding.leftDp.dp,
                            top = headerPadding.topDp.dp,
                            end = headerPadding.rightDp.dp,
                            bottom = headerPadding.bottomDp.dp,
                        ),
                    ),
            ) {
                ChromeSlotText(
                    text = slots.headerLeft,
                    alignment = Alignment.CenterStart,
                    style = textStyle,
                    modifier = Modifier.weight(1f),
                    slotWidthDp = InkChromeLayout.slotWidthDpAt(slotWidthsDp, InkChromeLayout.ORDINAL_HEADER_LEFT),
                    fontScale = fontScale,
                )
                ChromeSlotText(
                    text = slots.headerMiddle,
                    alignment = Alignment.Center,
                    style = textStyle,
                    modifier = Modifier.weight(1f),
                    slotWidthDp = InkChromeLayout.slotWidthDpAt(slotWidthsDp, InkChromeLayout.ORDINAL_HEADER_MIDDLE),
                    fontScale = fontScale,
                )
                ChromeSlotText(
                    text = slots.headerRight,
                    alignment = Alignment.CenterEnd,
                    style = textStyle,
                    modifier = Modifier.weight(1f),
                    slotWidthDp = InkChromeLayout.slotWidthDpAt(slotWidthsDp, InkChromeLayout.ORDINAL_HEADER_RIGHT),
                    fontScale = fontScale,
                )
            }
        }
        if (InkChromeLayout.needsRow(
                left = slots.footerLeft,
                middle = slots.footerMiddle,
                right = slots.footerRight,
                upstreamVisible = slots.footerVisible,
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    // a11y：整行挂合并描述（不 clearAndSet，子槽既有文本语义保留）。
                    .semantics { contentDescription = footerDescription(slots) }
                    .padding(
                        PaddingValues(
                            start = footerPadding.leftDp.dp,
                            top = footerPadding.topDp.dp,
                            end = footerPadding.rightDp.dp,
                            bottom = footerPadding.bottomDp.dp,
                        ),
                    ),
            ) {
                ChromeSlotText(
                    text = slots.footerLeft,
                    alignment = Alignment.CenterStart,
                    style = textStyle,
                    modifier = Modifier.weight(1f),
                    slotWidthDp = InkChromeLayout.slotWidthDpAt(slotWidthsDp, InkChromeLayout.ORDINAL_FOOTER_LEFT),
                    fontScale = fontScale,
                )
                ChromeSlotText(
                    text = slots.footerMiddle,
                    alignment = Alignment.Center,
                    style = textStyle,
                    modifier = Modifier.weight(1f),
                    slotWidthDp = InkChromeLayout.slotWidthDpAt(slotWidthsDp, InkChromeLayout.ORDINAL_FOOTER_MIDDLE),
                    fontScale = fontScale,
                )
                ChromeSlotText(
                    text = slots.footerRight,
                    alignment = Alignment.CenterEnd,
                    style = textStyle,
                    modifier = Modifier.weight(1f),
                    slotWidthDp = InkChromeLayout.slotWidthDpAt(slotWidthsDp, InkChromeLayout.ORDINAL_FOOTER_RIGHT),
                    fontScale = fontScale,
                )
            }
        }
    }
}

/**
 * 单槽文本：等宽占位 + 指定对齐；空槽照常占位但不落字、不画背景。
 *
 * [slotWidthDp] 为 null（默认 / 宽度表空 / 序号越界）时不接预截断，原样上屏走 Compose
 * 自带 Ellipsis / Clip；非 null 且样式为省略号收尾时，先按 em 槽宽预截断再上屏。
 */
@Composable
private fun ChromeSlotText(
    text: String,
    alignment: Alignment,
    style: ChromeTextStyle,
    modifier: Modifier = Modifier,
    slotWidthDp: Float? = null,
    fontScale: Float = 1f,
) {
    Box(modifier = modifier, contentAlignment = alignment) {
        // 电量图标槽：标记一（纯图标）/ 标记二（图标 + 内嵌数值）命中且规格非空 → 画纯
        // Compose Canvas 电池图标；不可达（规格 null）或普通文本槽一律回落既有 BasicText
        // 路径，非图标槽渲染逐字节不变。
        // a11y：Canvas 自身无语义，图标槽用 clearAndSetSemantics 以「电量 N%」描述替代；
        // 私有标记字符不进语义树，读屏不会念出控制字符。
        val iconSpec = InkChromeLayout.batteryIconSlotSpec(text)
        if (iconSpec != null) {
            val iconTint = InkChromeStyles.readableColor(
                style = style,
                backgroundArgb = InkTokens.BG_PAGE.toArgb(),
                fallbackArgb = InkTokens.textSecondary.toArgb(),
            )
            // 图标与壳内数字同槽叠放：语义收口在本包装 Box，数字不另挂语义节点；
            // 标记二且槽高 ≥ 20dp 才叠百分比数字，低于阈值只画图标（数字看不清不糊轮廓）。
            Box(
                modifier = Modifier.clearAndSetSemantics {
                    contentDescription = batteryDescription(iconSpec)
                },
                contentAlignment = Alignment.Center,
            ) {
                // 图标高 dp：排版字号是 sp，按 [fontScale] 折算 dp 口径（px = sp·fontScale·density
                // = dp·density，density 约去），与同排 BasicText 同倍率；fontScale=1f 时与现状同值。
                val iconHeightDp = style.fontSizeSp * fontScale
                BatteryIcon(
                    spec = iconSpec,
                    tintArgb = iconTint,
                    heightDp = iconHeightDp,
                )
                if (batteryIconTextVisible(iconSpec, iconHeightDp)) {
                    BasicText(
                        text = iconSpec.percent.toString(),
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = (style.fontSizeSp * BATTERY_TEXT_FONT_SCALE).sp,
                            // H5：与既有文本槽同一可读色保底口径，暗底退回主题 secondary。
                            color = Color(iconTint),
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
        } else if (!InkChromeLayout.slotIsEmpty(text)) {
            // W19：给了槽宽且为省略号收尾时，Compose 测量前先落 code point 边界预截断；
            // 未给槽宽（默认空列表）返回 null，displayText 回原值，路径与接线前一致。
            val displayText = InkChromeLayout.preTruncatedText(
                text = text,
                slotWidthDp = slotWidthDp,
                fontSizeSp = style.fontSizeSp,
                fontScale = fontScale,
                overflowEllipsis = style.overflowEllipsis,
            ) ?: text
            BasicText(
                text = displayText,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = style.fontSizeSp.sp,
                    // H5：显式选色与该书页面底色对比不足 3:1 时退回主题 secondary，暗底不落同色字。
                    color = Color(
                        InkChromeStyles.readableColor(
                            style = style,
                            backgroundArgb = InkTokens.BG_PAGE.toArgb(),
                            fallbackArgb = InkTokens.textSecondary.toArgb(),
                        ),
                    ),
                ),
                maxLines = InkChromeLayout.slotMaxLines(style),
                overflow = if (style.overflowEllipsis) TextOverflow.Ellipsis else TextOverflow.Clip,
                softWrap = false,
            )
        }
    }
}

/**
 * 浮层排版纯判定（H13 空态 / 异常态收口）：行是否绘制、槽是否落字、行数上限。
 *
 * 纯 JVM，不触 Compose 测量 / 不持 View 与 Context，可离线单测；Compose 层只把判定结果
 * 翻译成布局。需要装配层（`InkChromeSix` / `InkChromeValues`）才能修的问题不在本件。
 */
internal object InkChromeLayout {

    /** 槽位是否按空槽收口：空串、半角空格、全角空白等纯空白均不落字。 */
    fun slotIsEmpty(text: String): Boolean = text.isBlank()

    /**
     * 电量图标槽识别：标记一（`{电量图标}` 纯图标）/ 标记二（`{电量图标数值}` 图标 + 数值）
     * 命中且规格非空 → [BatteryIconSpec]；否则 `null`（普通文本 / `{电量}` 等回落既有
     * BasicText 路径）。不可达电量（规格 `null`）不画空壳电池。
     */
    fun batteryIconSlotSpec(text: String): BatteryIconSpec? = batteryIconSpecOfSlotText(text)

    /**
     * 整行是否需要绘制。
     *
     * 上游 `ChromeSlotTexts.headerVisible` / `footerVisible` 已做「模式允许 ∧ 至少一槽有字」
     * 裁决；这里再做一次空白兜底：上游若漏过纯空白串，三槽全空时不进 [Row]，避免留一条
     * 只占上下边距的空白行。上游显式不可见（模式关闭）时一律不画。
     */
    fun needsRow(left: String, middle: String, right: String, upstreamVisible: Boolean): Boolean =
        upstreamVisible && (!slotIsEmpty(left) || !slotIsEmpty(middle) || !slotIsEmpty(right))

    /** 槽位行数上限：至少 1；配合 `softWrap = false` 保证单行，超长走省略 / 裁剪。 */
    fun slotMaxLines(style: ChromeTextStyle): Int = style.maxLines.coerceAtLeast(1)

    // ---- W19：宽度预截断接线（纯 JVM 纯函数，不触 Compose 测量 / density）----

    /** 页眉左槽序号（六槽宽度表下标，与 [ChromeSlotTexts] 字段顺序一致）。 */
    const val ORDINAL_HEADER_LEFT: Int = 0

    /** 页眉中槽序号。 */
    const val ORDINAL_HEADER_MIDDLE: Int = 1

    /** 页眉右槽序号。 */
    const val ORDINAL_HEADER_RIGHT: Int = 2

    /** 页脚左槽序号。 */
    const val ORDINAL_FOOTER_LEFT: Int = 3

    /** 页脚中槽序号。 */
    const val ORDINAL_FOOTER_MIDDLE: Int = 4

    /** 页脚右槽序号。 */
    const val ORDINAL_FOOTER_RIGHT: Int = 5

    /**
     * 按序号取槽宽 dp；宽度表为空、序号越界或槽宽非正 → null（不启用预截断，回原路径）。
     *
     * 空列表是默认基线：本函数对 `emptyList()` 恒返回 null，保证默认调用方一条截断路径
     * 都不进入。
     */
    fun slotWidthDpAt(slotWidthsDp: List<Float>, ordinal: Int): Float? {
        if (slotWidthsDp.isEmpty()) return null
        val widthDp = slotWidthsDp.getOrNull(ordinal) ?: return null
        return if (widthDp > 0f) widthDp else null
    }

    /**
     * dp 槽宽 → em 槽宽换算（纯 JVM）。
     *
     * Compose 语义：`px = dp · density`，`px = sp · fontScale · density`；两式相除
     * density 约去，槽内可容半角字符数 `maxEm = slotWidthDp / (fontSizeSp · fontScale)`。
     * fontScale=1 时 sp 与 dp 同尺；fontScale≠1 时可容字符数按 `1 / fontScale` 收缩。
     * 宽度 / 字号 / 倍率任一 ≤0 → 0f（非法槽，预截断落空串），不产负 em。
     *
     * 已知偏差：比例字体下 ASCII 实际常窄于 1em、全角常不满 2em，本口径不读
     * `FontMetrics`；fontScale 未由 Shell 实读注入时按 1f 兜底，偏差登记在未闭合台账。
     */
    fun slotWidthEm(slotWidthDp: Float, fontSizeSp: Float, fontScale: Float = 1f): Float {
        if (slotWidthDp <= 0f || fontSizeSp <= 0f || fontScale <= 0f) return 0f
        return slotWidthDp / (fontSizeSp * fontScale)
    }

    /**
     * 预截断文本（W19 接线）。
     *
     * 口径：
     *  - [slotWidthDp] 为 null（默认空列表 / 越界 / 非正）→ 返回 null，渲染层原样上屏，
     *    走原 `BasicText` + `TextOverflow.Ellipsis` 路径，行为与接线前逐字节等价；
     *  - [overflowEllipsis] 为 false（Clip 收尾）→ 返回 null，不擅自给无省略号样式加省略；
     *  - 否则按 [slotWidthEm] 折算 em，交 `InkChromeTextWidth.truncateToWidth` 在
     *    code point 边界落刀，结果串宽度不超过槽宽（省略号自身宽度计入）。
     */
    fun preTruncatedText(
        text: String,
        slotWidthDp: Float?,
        fontSizeSp: Float,
        overflowEllipsis: Boolean,
        fontScale: Float = 1f,
    ): String? {
        if (slotWidthDp == null || !overflowEllipsis) return null
        val maxEm = slotWidthEm(slotWidthDp, fontSizeSp, fontScale)
        return InkChromeTextWidth.truncateToWidth(text, maxEm)
    }

    // ---- W23：Shell 宽度表装配（纯 JVM 纯函数，不触 Compose 测量 / density）----

    /**
     * 单槽可用宽下限（dp）：宽度表里的槽宽一律顶到该下限，**预截断路径永不停用**。
     *
     * 取值依据：12sp 下半角字符宽 ≈ 12dp，省略号 ≈ 12dp；能容下「一个半角基字 + 省略号」
     * 的最小槽宽约 24dp。极端窄屏（净宽不足三槽 × 24dp）时按该下限截断，
     * 宁可截得更狠，也不允许出现"关掉截断、让页眉盖到正文上"的降级路径。
     */
    const val MIN_SLOT_WIDTH_DP: Float = 24f

    /**
     * 把槽宽表逐项顶到 [MIN_SLOT_WIDTH_DP]：非有限值（NaN / ±Inf）与低于下限者取下限。
     *
     * 语义：截断能力与屏幕尺寸无关——屏幕再窄也照常截断，只是截断宽度更保守。
     */
    fun clampedSlotWidths(
        widths: List<Float>,
        floorDp: Float = MIN_SLOT_WIDTH_DP,
    ): List<Float> {
        val floor = if (floorDp.isFinite() && floorDp > 0f) floorDp else MIN_SLOT_WIDTH_DP
        return widths.map { w -> if (w.isFinite() && w > floor) w else floor }
    }

    /**
     * 一行三槽净宽分配（纯 JVM，可离线单测）。
     *
     * 口径：行内左右 padding 先扣，剩余净宽由 [slotCount] 个槽按等宽（Row 现有
     * `Modifier.weight(1f)` 三等分）分配。槽间空隙 = 0dp：现有 Row 无显式 `Spacer` /
     * `Arrangement.spacedBy`，槽与槽之间不另占宽度，故不扣槽间空隙（空隙口径以
     * `InkChromeLayout` 现有实现为准）。
     *
     * 非法输入归一：行宽 / 左 / 右 padding 非有限值（NaN、±Inf）或负值先夹 0；
     * 净宽 ≤ 0 时各槽 0f；槽数 < 1 按 1 计。不产负槽宽。
     *
     * @param rowWidthDp 行总宽 dp（`BoxWithConstraints.maxWidth.value`）。
     * @param leftPaddingDp 行左边距 dp（页眉 / 页脚行内 padding 左值）。
     * @param rightPaddingDp 行右边距 dp（页眉 / 页脚行内 padding 右值）。
     * @param slotCount 槽数，默认 3。
     * @return 与槽序号同序的净宽 dp 表；长度 = [slotCount]。
     */
    fun rowSlotWidthsDp(
        rowWidthDp: Float,
        leftPaddingDp: Float,
        rightPaddingDp: Float,
        slotCount: Int = 3,
    ): List<Float> {
        val width = if (rowWidthDp.isFinite()) rowWidthDp.coerceAtLeast(0f) else 0f
        val left = if (leftPaddingDp.isFinite()) leftPaddingDp.coerceAtLeast(0f) else 0f
        val right = if (rightPaddingDp.isFinite()) rightPaddingDp.coerceAtLeast(0f) else 0f
        val net = (width - left - right).coerceAtLeast(0f)
        val count = slotCount.coerceAtLeast(1)
        val slot = net / count
        return List(count) { slot }
    }

    /**
     * 宽度表是否"达标"（**仅诊断口径**）。
     *
     * 注意：本函数不再用于开关预截断路径。Shell 侧一律走 [clampedSlotWidths] 顶到下限，
     * 因此任何屏幕尺寸下截断都生效——不存在"表不达标就关掉截断"的降级分支。
     *
     * 判否口径：空表；长度 ≠ 六槽数（页眉左 / 中 / 右 0/1/2，页脚左 / 中 / 右 3/4/5）；
     * 任一槽宽非有限值（NaN、±Inf）、负值，或低于 [MIN_SLOT_WIDTH_DP]（尺寸不足）。
     */
    fun widthTableUsable(widths: List<Float>): Boolean {
        if (widths.size != ORDINAL_FOOTER_RIGHT + 1) return false
        return widths.all { w -> w.isFinite() && w >= MIN_SLOT_WIDTH_DP }
    }
}
