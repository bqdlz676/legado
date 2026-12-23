package io.legado.app.ui.book.read.ink

import kotlin.math.max

/**
 * 壳层页眉 / 页脚字号预算裁决（W7-A，纯 JVM，不触 Compose / Android）。
 *
 * [InkChromeMetrics] 提供两行总高估算与按可用高度反推字号的纯函数；本件只做
 * 壳层口径的一道裁决：
 *  1. 可用高度口径：从整页视口高度里先扣掉正文保底高度 [BODY_MIN_HEIGHT_DP]
 *     与底栏高度 [bottomBarDp]，余量才是页眉 + 页脚两行可占用的预算；
 *  2. 兜底降档：两行总高超过预算才进入 [InkChromeMetrics.fitFontSizeSp] 降档流程，
 *     从期望字号起按 1sp 步进下压，触底 [ChromeTextStyle] 字号下限（默认 9sp）；
 *     降档后字号与期望相等时返回原实例，不新建等价 `copy`。
 *
 * 旧版 35% 占比门限（`HEADER_FOOTER_HEIGHT_GATE_RATIO`）已移除：是否给正文留高
 * 改由 [BODY_MIN_HEIGHT_DP] 这一可推导、可实证收紧的高度常量表达。公式推导、
 * 常量依据与新旧行为对照见交付桶 `行为规格.md`。
 */
internal object InkChromeBudget {

    /**
     * 正文保底高度（dp）：视口里必须留给正文阅读面的最小高度，页眉 / 页脚两行
     * 预算 = 视口高 − 本常量 − 底栏高。
     *
     * 推导（依据见 `行为规格.md` §3）：
     *  - 正文默认字号 20sp（`ReadBookConfig.textSize`，bc-1210 ReadBookConfig.kt:931）；
     *  - 正文单行高 ≈ 字号 × 1.2（Android TextView 默认行高系数）+ 行距附加
     *    `lineSpacingExtra` 12dp（同文件 :933）≈ 36dp/行；
     *  - 保底行数 N = 3：任一屏（含分屏 / 短屏）至少还应露出 3 行正文，3 × 36 = 108dp；
     *  - 向上取整留余量（段距 2dp 与字号浮动）→ 120dp。
     *
     * 标注：当前为保守取值，**待 W7-B 真机实证收紧**（实测一屏可见行数后回调 N 与
     * 行高系数）；实证前不允许把本常量下调。
     */
    const val BODY_MIN_HEIGHT_DP: Float = 120f

    /** 正文保底可见行数（[bodyFloorDpFor] 默认）：任一屏至少露出的正文行数。 */
    internal const val BODY_FALLBACK_LINES: Int = 3

    /** 行距附加 dp（[bodyFloorDpFor] 默认）：行间额外间距，按 `(行数 − 1)` 叠加。 */
    internal const val BODY_LINE_SPACING_DP: Float = 12f

    /**
     * 按壳层预算高度裁决槽位文本样式是否需要降档（纯函数，可离线单测）。
     *
     * 等价性：降档后字号与 [preferred] 原字号相等时，直接返回 [preferred] 同一
     * 实例；仅确有下压时才 `copy(fontSizeSp = …)`，其余字段（颜色 / 行数 / 省略）
     * 原样保留。
     *
     * 可用高度：`available = (viewHeightDp - bodyMinHeightDp - bottomBarDp)`，
     * 负值夹 0；两行总高 ≤ available 判定为常规排版，原样返回入参样式。
     * 视口高 / 底栏高为 NaN / ±Inf 时按既有夹零口径归 0f；保底高非法（NaN / ±Inf /
     * 负）则视为占满整屏，预算归零（原实现减法产出 NaN / Inf 后经 `coerceAtLeast(0f)`
     * 无法归一，会把非法预算带进比较分支）。
     *
     * @param preferred 配置侧槽位样式（字号 / 颜色 / 单行省略）。
     * @param viewHeightDp 视口整页高度 dp（`BoxWithConstraints.maxHeight.value`）；
     *        注意这是整页高度，正文保底高与底栏高在函数内部再扣。
     * @param bodyMinHeightDp 正文保底高度 dp，默认 [BODY_MIN_HEIGHT_DP]；
     *        单测可显式覆盖以模拟分屏 / 短屏口径。
     * @param bottomBarDp 底栏高度 dp，缺省 0f；底栏接入待 W7-C 路结论，
     *        接入后由 Shell 传入 `InkTokens.BOTTOM_BAR_HEIGHT` 对应 dp。
     * @param headerTopDp 页眉上边距 dp（已含安全区合并结果）。
     * @param headerBottomDp 页眉下边距 dp。
     * @param footerTopDp 页脚上边距 dp。
     * @param footerBottomDp 页脚下边距 dp（已含安全区合并结果）。
     * @param minSp 字号下限 sp，默认 9sp。
     */
    fun fitStyle(
        preferred: ChromeTextStyle,
        viewHeightDp: Float,
        bodyMinHeightDp: Float = BODY_MIN_HEIGHT_DP,
        bottomBarDp: Float = 0f,
        headerTopDp: Float,
        headerBottomDp: Float,
        footerTopDp: Float,
        footerBottomDp: Float,
        minSp: Float = InkChromeMetrics.MIN_CHROME_FONT_SP,
    ): ChromeTextStyle {
        val viewHeight = if (viewHeightDp.isFinite()) viewHeightDp else 0f
        // 保底高非法（NaN / ±Inf / 负）视为占满整屏：壳层预算归零，不再给页眉 / 页脚留高；
        // 夹零口径把非法保底高归 0f 等于把预算放大到整屏，+Inf 保底高会漏过降档。
        val bodyHeight = if (bodyMinHeightDp.isFinite() && bodyMinHeightDp >= 0f) {
            bodyMinHeightDp
        } else {
            viewHeight
        }
        val barHeight = if (bottomBarDp.isFinite()) bottomBarDp else 0f
        val available = (viewHeight - bodyHeight - barHeight).coerceAtLeast(0f)
        val rowsHeight = InkChromeMetrics.chromeRowsHeightDp(
            fontSizeSp = preferred.fontSizeSp,
            headerTopDp = headerTopDp,
            headerBottomDp = headerBottomDp,
            footerTopDp = footerTopDp,
            footerBottomDp = footerBottomDp,
        )
        // 常规排版：两行总高未超预算，原样返回，Shell 侧行为 0 变化。
        if (rowsHeight <= available) return preferred

        val fitted = InkChromeMetrics.fitFontSizeSp(
            preferredSp = preferred.fontSizeSp,
            availableHeightDp = available,
            headerTopDp = headerTopDp,
            headerBottomDp = headerBottomDp,
            footerTopDp = footerTopDp,
            footerBottomDp = footerBottomDp,
            minSp = minSp,
        )
        return if (fitted == preferred.fontSizeSp) preferred else preferred.copy(fontSizeSp = fitted)
    }

    // ---- W20：大字号 / 小屏预算缓解（只调预算口径；不修 H23 浮层压正文首行）----
    //
    // 背景（实测口径见 patch250-w16-geometry 几何账本）：chrome 是浮层，不吃正文排版区，
    // 正文满窗排版；大字号 / 小屏下页眉整行仍会压住正文首行带（H23 跨线未修，需引擎
    // 可见高口径配合）。本线可改的只有预算口径：把正文保底高从固定 120dp 改为随字号
    // 放大，预算余量收紧后更早触发槽位字号降档，让页眉 / 页脚行带变更薄。
    //
    // 边界：本区域新增两个纯函数；[fitStyle] 既有形参与语义未改，[InkReaderShell] 调用
    // 未改（接线建议见交付桶《行为规格.md》）。降档只让浮层变更薄，不消除浮层与正文
    // 首行带的叠压关系——那是 H23，不在本线闭合范围。

    /**
     * 正文保底高随字号放大（纯函数，纯 JVM，可离线单测）。
     *
     * 口径：`max(floorDp, fontSizeSp · lineHeightFactor · minLines + lineSpacingDp · (minLines − 1))`，
     * 即按保底行数 × 单行文本高，再叠行距附加；结果不低于固定保底 [floorDp]（默认
     * [BODY_MIN_HEIGHT_DP]）。
     *
     * 非法输入归一：字号 / 行高系数 / 行距附加为 NaN、±Inf 或负值，或保底行数 < 1，
     * 结果回落 [floorDp]；[floorDp] 本身非法（负 / 非有限值）则不再叠加公式抬升，
     * 直接回落 [BODY_MIN_HEIGHT_DP]，不产负保底高。
     *
     * 数值核对（默认系数 1.45、3 行、行距 12dp）：
     *  - 12sp：`12×1.45×3 + 12×2 = 76.2` → max(120, 76.2) = **120f**（现状不变）；
     *  - 20sp：`20×1.45×3 + 24 = 111` → max(120, 111) = **120f**；
     *  - 30sp：`30×1.45×3 + 24 = 154.5` → **154.5f**；
     *  - 50sp：`50×1.45×3 + 24 = 241.5` → **241.5f**。
     *
     * @param fontSizeSp 正文当前字号 sp（接线后取 `ReadBookConfig.textSize` 口径）。
     * @param lineHeightFactor 单行高系数，默认 [InkChromeMetrics.LINE_HEIGHT_FACTOR] 1.45。
     * @param minLines 保底可见行数，默认 3。
     * @param lineSpacingDp 行距附加 dp（行间），默认 12dp。
     * @param floorDp 固定保底高 dp，默认 [BODY_MIN_HEIGHT_DP]。
     */
    fun bodyFloorDpFor(
        fontSizeSp: Float,
        lineHeightFactor: Float = InkChromeMetrics.LINE_HEIGHT_FACTOR,
        minLines: Int = BODY_FALLBACK_LINES,
        lineSpacingDp: Float = BODY_LINE_SPACING_DP,
        floorDp: Float = BODY_MIN_HEIGHT_DP,
    ): Float {
        val floor = if (floorDp.isFinite() && floorDp >= 0f) floorDp else BODY_MIN_HEIGHT_DP
        // 保底高入参本身非法（NaN / ±Inf / 负）：直接回落固定常量，不沿用非法值，
        // 也不再叠加字号公式抬升（否则非法保底会被 raw 顶高，失去保底意义）。
        if (!floorDp.isFinite() || floorDp < 0f) {
            return BODY_MIN_HEIGHT_DP
        }
        if (!fontSizeSp.isFinite() || fontSizeSp < 0f ||
            !lineHeightFactor.isFinite() || lineHeightFactor < 0f ||
            minLines < 1 ||
            !lineSpacingDp.isFinite() || lineSpacingDp < 0f
        ) {
            return floor
        }
        val raw = fontSizeSp * lineHeightFactor * minLines +
            lineSpacingDp * (minLines - 1)
        return max(floor, raw)
    }

    /**
     * 按「字号自适应保底高」走同一套降档流程（纯函数，纯 JVM）。
     *
     * 内部把 `bodyMinHeightDp = bodyFloorDpFor(fontSizeSp)` 喂给既有 [fitStyle]，
     * **复用同一个**可用高度扣减与 [InkChromeMetrics.fitFontSizeSp] 降档流程，不另抄一份
     * 降档逻辑；等价性语义（字号没变返回原实例，确有下压只 copy 字号）与 [fitStyle] 一致。
     *
     * 与 [fitStyle] 的唯一口径差：正文保底高不再写死 [BODY_MIN_HEIGHT_DP]，而随
     * [fontSizeSp] 放大；大字号下预算余量收紧，槽位字号更早降档。注意这只是预算侧缓解：
     * 降档后浮层行带变薄，但浮层仍叠在正文首行带上（H23 跨线未修，见《未闭合.md》）。
     *
     * @param fontSizeSp 正文当前字号 sp，用于派生保底高 [bodyFloorDpFor]。
     * @param preferred 配置侧槽位样式（字号 / 颜色 / 单行省略）。
     * @param viewHeightDp 视口整页高度 dp。
     * @param bottomBarDp 底栏高度 dp，缺省 0f（同 [fitStyle] 口径；底栏预留已并入页脚下边距）。
     * @param headerTopDp 页眉上边距 dp（已含安全区合并结果）。
     * @param headerBottomDp 页眉下边距 dp。
     * @param footerTopDp 页脚上边距 dp。
     * @param footerBottomDp 页脚下边距 dp（已含安全区合并结果）。
     * @param minSp 字号下限 sp，默认 9sp。
     */
    fun fitStyleFor(
        fontSizeSp: Float,
        preferred: ChromeTextStyle,
        viewHeightDp: Float,
        bottomBarDp: Float = 0f,
        headerTopDp: Float,
        headerBottomDp: Float,
        footerTopDp: Float,
        footerBottomDp: Float,
        minSp: Float = InkChromeMetrics.MIN_CHROME_FONT_SP,
    ): ChromeTextStyle {
        val bodyMinHeightDp = bodyFloorDpFor(fontSizeSp = fontSizeSp)
        return fitStyle(
            preferred = preferred,
            viewHeightDp = viewHeightDp,
            bodyMinHeightDp = bodyMinHeightDp,
            bottomBarDp = bottomBarDp,
            headerTopDp = headerTopDp,
            headerBottomDp = headerBottomDp,
            footerTopDp = footerTopDp,
            footerBottomDp = footerBottomDp,
            minSp = minSp,
        )
    }
}
