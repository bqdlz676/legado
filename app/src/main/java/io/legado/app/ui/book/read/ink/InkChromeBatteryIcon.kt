package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * 页眉 / 页脚「电量图标」槽：百分比 → 图标几何规格（纯 JVM）+ 纯 Compose Canvas 绘制。
 *
 * 背景：基线 `patch248-hf-w7` 里 `{电量图标}` / `{电量图标数值}` 经 `InkChromeSix.renderTemplate`
 * 降级为 `nn%` 文本（ink 壳不画图标，无 drawable 依赖）；w28 先把纯图标槽从文本路径拆出来，
 * 由本件用 `Canvas` 画外壳 + 正极凸起 + 内部填充；本波（w35）把 `{电量图标数值}` 从 `nn%`
 * 纯文本升级为「电池图标 + 壳内内嵌数字」，与旧壳 `BatteryLevelSpan(level, showLevel=true)`
 * 口径对齐（数字画进图标壳内，不再另起一段百分比文本）。
 *
 * 分工：
 *  - [batteryIconSpec] 是纯 JVM 纯函数：电量百分比 → [BatteryIconSpec]（填充比 / 档位 /
 *    充电态 / 是否内嵌数值），不触 Compose / View / Context，可离线单测；
 *  - [BatteryIcon] 只按 spec 把几何翻译成 Canvas 绘制；描边宽度复用
 *    [safeThicknessPx] 口径（任何 density 下 ≥1px hairline，见 `InkChromeDivider.kt`）。
 *
 * 不可达不画（验收③）：`batteryPercent < 0`（`InkChromeLive.BATTERY_UNAVAILABLE` 哨兵）
 * 时 [batteryIconSpec] 返回 `null`；浮层拿到 `null` 连空壳电池都不画，不假装有电。
 */

/** 纯图标槽标记前缀（控制符 SOH，标记一）：`{电量图标}` 槽在装配层编码为「标记一 + 百分比」，浮层识别后画 Canvas 图标，不进文本渲染。 */
internal const val BATTERY_ICON_MARKER: Char = '\u0001'

/** 图标 + 内嵌数值槽标记前缀（控制符 STX，标记二）：`{电量图标数值}` 槽编码为「标记二 + 百分比」，浮层画图标并在壳内画数字。 */
internal const val BATTERY_NUMBER_MARKER: Char = '\u0002'

/** 内嵌数值可上屏的最小槽高 dp：低于此值数字在电池壳内看不清，只画图标（外壳 / 填充），不叠数字。 */
internal const val BATTERY_MIN_TEXT_HEIGHT_DP: Float = 20f

/** 壳内数字字号相对槽高的比例：数字帽高落在电池壳体内，不顶出外壳上下沿。 */
internal const val BATTERY_TEXT_FONT_SCALE: Float = 0.6f

/** 电池外壳宽高比：外壳宽 = 图标高 × 本系数。 */
internal const val BODY_WIDTH_RATIO: Float = 1.7f

/** 正极凸起宽高比：凸起宽 = 图标高 × 本系数。 */
internal const val NUB_WIDTH_RATIO: Float = 0.22f

/** 正极凸起高占比：凸起高 = 图标高 × 本系数。 */
internal const val NUB_HEIGHT_RATIO: Float = 0.42f

/** 档位 0：电量为空（0%），外壳内不画填充。 */
private const val LEVEL_EMPTY: Int = 0

/** 档位 1：低电量（1–10%）。 */
private const val LEVEL_LOW: Int = 1

/** 档位 2：偏低（11–25%）。 */
private const val LEVEL_MID: Int = 2

/** 档位 3：偏高（26–50%）。 */
private const val LEVEL_HIGH: Int = 3

/** 档位 4：充足（51–100%）。 */
private const val LEVEL_FULL: Int = 4

/**
 * 电池图标规格（冻结契约，前四字段名 / 顺序不可改；[showText] 为 w35 追加的末位默认形参）。
 *
 * @property percent 归一后的电量百分比（已夹取到有效区间）。
 * @property fillRatio 外壳内填充占比，`0f..1f`；0 = 空壳，1 = 满格。
 * @property showBolt 是否画充电闪电；当前恒 `false`（充电态不在本波口径内）。
 * @property level 低电量差异化档位 0..4；分档边界见 [batteryIconSpec]。
 * @property showText 是否在图标壳内内嵌百分比数字；`false`（默认）= 纯图标槽，
 *   `true` = 图标 + 数值槽。默认 `false` 保持既有构造 / 既有调用点二进制兼容。
 */
data class BatteryIconSpec(
    val percent: Int,
    val fillRatio: Float,
    val showBolt: Boolean,
    val level: Int,
    val showText: Boolean = false,
)

/**
 * 电量百分比 → 电池图标规格（纯 JVM 纯函数，可离线单测）。
 *
 * 口径：
 *  - `percent < 0`：不可达哨兵（`InkChromeLive.BATTERY_UNAVAILABLE = -1`），返回 `null`，
 *    浮层什么都不画（连空壳都不画）；
 *  - 有效区间默认 `[minPct, maxPct] = [0, 100]`；`percent` 先夹到该区间，填充比 =
 *    `(clamped − minPct) / (maxPct − minPct)`，再夹回 `0f..1f`；
 *  - 非法区间兜底：`minPct > maxPct` 或区间宽度 ≤ 0 时回落默认 `[0, 100]`，不抛异常、
 *    不产负填充比；
 *  - 档位分档（按夹取后的百分比）：
 *    `≤0` → [LEVEL_EMPTY]；`1–10` → [LEVEL_LOW]；`11–25` → [LEVEL_MID]；
 *    `26–50` → [LEVEL_HIGH]；`51–100` → [LEVEL_FULL]。
 *
 * @param percent 电量百分比；`<0` 视为不可达。
 * @param minPct 区间下界，默认 0。
 * @param maxPct 区间上界，默认 100。
 * @param showText 图标壳内是否内嵌百分比数字；默认 `false`（纯图标槽）。
 */
fun batteryIconSpec(
    percent: Int,
    minPct: Int = 0,
    maxPct: Int = 100,
    showText: Boolean = false,
): BatteryIconSpec? {
    if (percent < 0) return null

    val lo: Int
    val hi: Int
    if (minPct > maxPct || maxPct - minPct <= 0) {
        lo = 0
        hi = 100
    } else {
        lo = minPct
        hi = maxPct
    }

    val clamped = percent.coerceIn(lo, hi)
    val fillRatio = ((clamped - lo).toFloat() / (hi - lo)).coerceIn(0f, 1f)
    val level = when {
        clamped <= 0 -> LEVEL_EMPTY
        clamped <= 10 -> LEVEL_LOW
        clamped <= 25 -> LEVEL_MID
        clamped <= 50 -> LEVEL_HIGH
        else -> LEVEL_FULL
    }
    return BatteryIconSpec(
        percent = clamped,
        fillRatio = fillRatio,
        showBolt = false,
        level = level,
        showText = showText,
    )
}

/**
 * 纯图标槽（标记一）专用解析：只认 [BATTERY_ICON_MARKER]；命中且其后是可解析整数时，
 * 交 [batteryIconSpec] 出规格（`showText=false`）。
 *
 * 标记二槽、普通文本、标记缺失 / 数字不可解析 / 不可达 → `null`，不抛异常。
 */
internal fun batteryIconOnlySpecOf(text: String): BatteryIconSpec? =
    parseBatterySlot(text, BATTERY_ICON_MARKER, showText = false)

/**
 * 图标 + 内嵌数值槽（标记二）专用解析：只认 [BATTERY_NUMBER_MARKER]；命中且其后是可解析
 * 整数时，交 [batteryIconSpec] 出规格（`showText=true`）。
 *
 * 标记一槽、普通文本、标记缺失 / 数字不可解析 / 不可达 → `null`，不抛异常。
 */
internal fun batteryIconTextSpecOf(text: String): BatteryIconSpec? =
    parseBatterySlot(text, BATTERY_NUMBER_MARKER, showText = true)

/**
 * 槽文本 → 电池图标规格（纯 JVM 纯函数，浮层识别入口）。
 *
 * 标记一（纯图标槽）/ 标记二（图标 + 数值槽）均识别，分别置 `showText` 旗标；其余文本
 * （普通 `{书名}` / `{时间}` / `{电量}` / 旧降级的 `nn%` 等）一律返回 `null`，回落既有
 * `BasicText` 文本路径。
 *
 * 标记缺失 / 解析不出整数 → `null`（不抛异常、不走文本兜底之外的分支）。
 */
internal fun batteryIconSpecOfSlotText(text: String): BatteryIconSpec? =
    batteryIconOnlySpecOf(text) ?: batteryIconTextSpecOf(text)

/** 槽文本按指定标记解析：标记不符 / 空串 / 整数不可解析 / 不可达 → `null`。 */
private fun parseBatterySlot(
    text: String,
    marker: Char,
    showText: Boolean,
): BatteryIconSpec? {
    if (text.isEmpty() || text[0] != marker) return null
    val digits = text.substring(1).trim()
    val percent = digits.toIntOrNull() ?: return null
    return batteryIconSpec(percent, showText = showText)
}

/**
 * 内嵌数值是否随图标上屏（纯 JVM 判定，可离线单测）。
 *
 * 口径：规格 `showText=true` 且槽高 `heightDp` ≥ [BATTERY_MIN_TEXT_HEIGHT_DP] 才叠数字；
 * 低于阈值的槽即便要求数值也不画——壳内字号过小看不清，避免糊在电池轮廓上。
 * `heightDp` 非有限值（NaN / ±Inf）兜底 `false`，不把非法槽高判成可达。
 *
 * @param spec 图标规格；`showText=false` 时恒 `false`。
 * @param heightDp 槽高 dp（与浮层传入图标的 `heightDp` 同尺）。
 */
internal fun batteryIconTextVisible(spec: BatteryIconSpec, heightDp: Float): Boolean =
    spec.showText && heightDp.isFinite() && heightDp >= BATTERY_MIN_TEXT_HEIGHT_DP

/**
 * 按 [spec] 画电池图标：外壳 + 右侧正极凸起 + 内部填充。
 *
 * 几何口径（以图标高 `heightDp` 为基准）：
 *  - 外壳宽 = `1.7 × 高`；正极凸起宽 = `0.22 × 高`、高 = `0.42 × 高`，居中外壳右侧；
 *  - 描边宽度走 [safeThicknessPx]（1dp 口径，任何 density ≥1px）；
 *  - 内部填充宽 = `内宽 × spec.fillRatio`，填充比为 0 时不画填充矩形；
 *  - 内嵌数值槽（`spec.showText=true`）按旧壳口径不画内部填充：数字替代填充位；
 *  - 配色：外壳 / 凸起 / 填充统一用 `tintArgb`；充电闪电（`showBolt`）当前恒不画。
 *
 * @param spec 图标规格；调用方须保证非空（`null` 规格不进入本 Composable）。
 * @param tintArgb 图标配色 ARGB。
 * @param heightDp 图标高 dp；宽按 1.7:1 自动派生。
 * @param modifier 布局修饰。
 */
@Composable
fun BatteryIcon(
    spec: BatteryIconSpec,
    tintArgb: Int,
    heightDp: Float,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val heightPx = with(density) { heightDp.dp.toPx() }
    val strokePx = safeThicknessPx(LINE_THICKNESS_DP, density.density)
    val tint = Color(tintArgb)

    Canvas(modifier = modifier) {
        val h = heightPx.coerceAtLeast(strokePx)
        val bodyWidth = h * BODY_WIDTH_RATIO
        val nubWidth = h * NUB_WIDTH_RATIO
        val nubHeight = h * NUB_HEIGHT_RATIO
        val totalWidth = bodyWidth + nubWidth

        val bodyLeft = (size.width - totalWidth) / 2f
        val bodyTop = (size.height - h) / 2f
        val bodyRight = bodyLeft + bodyWidth
        val bodyBottom = bodyTop + h

        // 外壳描边
        drawRect(
            color = tint,
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyWidth, h),
            style = Stroke(strokePx),
        )

        // 正极凸起（外壳右侧居中）
        val nubLeft = bodyRight
        val nubTop = bodyTop + (h - nubHeight) / 2f
        drawRect(
            color = tint,
            topLeft = Offset(nubLeft, nubTop),
            size = Size(nubWidth, nubHeight),
            style = Stroke(strokePx),
        )

        // 内部填充：描边半宽内缩，填充宽按 fillRatio 派生；内嵌数值槽不画填充（数字占位）。
        val inner = strokePx / 2f
        val innerLeft = bodyLeft + inner
        val innerTop = bodyTop + inner
        val innerWidth = bodyWidth - inner * 2f
        val innerHeight = bodyBottom - innerTop - inner
        val fillWidth = innerWidth * spec.fillRatio
        if (fillWidth > 0f && !spec.showText) {
            drawRect(
                color = tint,
                topLeft = Offset(innerLeft, innerTop),
                size = Size(fillWidth, innerHeight),
            )
        }
    }
}
