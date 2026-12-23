package io.legado.app.ui.book.read.ink

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 页眉 / 页脚边距 + 安全区 → 行内实际 padding（纯 JVM，可离线单测）。
 *
 * 口径对齐旧壳 `PageView`：`ReadBookConfig.headerPadding* / footerPadding*` 八值单位为 dp，
 * 负值在设置侧未钳位时本层兜底夹到 0；页眉顶部 / 页脚底部再与系统安全区（状态栏 / cutout、
 * 导航条）取 max，避免槽位压到系统栏。
 *
 * 本件不碰 Compose / Android：不读 View、不读宿主 density，安全区以 dp 浮点入参，
 * 装配层把 px inset 经 [dpToSafeDp] 换算后喂入。输出 [ChromeRowPadding] 供
 * `InkChromeOverlay` 行内 padding 使用；装饰线纵向位置由 [headerLineYDp] / [footerLineYDp]
 * 按行高 + 字号估算，供 `InkChromeDivider` 画线定位。
 */
object InkChromeMetrics {

    /**
     * 文本行高估算系数：字号 sp → 行高 dp。
     *
     * 依据：Android 单行文本默认行高约为字号的 1.2–1.5 倍；取 1.45 偏松侧，给上下
     * 留白，装饰线压在文字行下方 / 上方时不贴字、不切笔画。
     */
    const val LINE_HEIGHT_FACTOR: Float = 1.45f

    /** 页脚线距文字行的额外间隙（dp）：页脚线在文字行上方，留 6dp 呼吸位。 */
    private const val FOOTER_LINE_GAP_DP: Float = 6f

    /** 线位置兜底最小值（dp）：任何输入都不允许出现 0 或负 y。 */
    private const val MIN_LINE_Y_DP: Float = 1f

    /** 槽位字号降档触底下限（sp）：[fitFontSizeSp] 与预算层 [InkChromeBudget] 共用下限。 */
    internal const val MIN_CHROME_FONT_SP: Float = 9f

    /** 收起态底栏金色细线高度（dp）：底栏收起时页脚避让的条带高度。 */
    internal const val COLLAPSED_BAR_HEIGHT_DP: Float = 4f

    /**
     * px → dp。density ≤ 0（未初始化 / 异常）兜底返回 0f，不产负边距。
     *
     * 非有限 density（NaN / ±Inf）同 ≤0 口径兜底 0f：原实现 `NaN <= 0f` 比较恒 false，
     * 会落到除法分支把 NaN 原样除出；现入口先 [Float.isFinite] 守卫，非法密度不进除法。
     *
     * @param px 系统安全区像素值。
     * @param density 屏幕密度；0、负数或非有限值按兜底处理。
     */
    fun dpToSafeDp(px: Int, density: Float): Float =
        if (density.isFinite() && density > 0f) px.toFloat() / density else 0f

    /**
     * 两路 px inset 取 max（纯函数，负数先夹 0）。
     *
     * 用于把系统栏（状态栏 / 导航条）与异形屏挖孔（displayCutout）两路 inset 在同一轴向
     * 归一：任一路非法负值都按 0 处理，不产负边距；两路都为 0 时结果为 0。
     *
     * @param aPx 第一路 inset px（如 systemBars 轴向值）。
     * @param bPx 第二路 inset px（如 displayCutout 轴向值）；普通屏挖孔为 0。
     * @return 两路夹 0 后的较大值 px。
     */
    fun insetMaxPx(aPx: Int, bPx: Int): Int =
        max(aPx.coerceAtLeast(0), bPx.coerceAtLeast(0))

    /**
     * 顶 / 底安全区归一为 dp（纯函数，可离线单测）。
     *
     * 顶 = max(状态栏 px, cutout.top px)；底 = max(导航条 px, cutout.bottom px)；
     * 各自先经 [insetMaxPx] 夹 0，再除以 density 转 dp。density ≤ 0 时两路兜底落 0f；
     * 任何一路 px 为负按 0 处理。横屏挖孔的左 / 右 inset 不在本函数口径内（由正文排版负责）。
     *
     * @param topSystemPx 顶部系统栏 px（systemBars.top，状态栏）。
     * @param topCutoutPx 顶部挖孔 px（displayCutout.top）；无挖孔普通屏为 0。
     * @param bottomSystemPx 底部系统栏 px（systemBars.bottom，导航条）。
     * @param bottomCutoutPx 底部挖孔 px（displayCutout.bottom）；无挖孔普通屏为 0。
     * @param density 屏幕密度；0 或负数按兜底处理。
     * @return `Pair(topSafeDp, bottomSafeDp)`，均为非负 dp。
     */
    fun safeInsetsDp(
        topSystemPx: Int,
        topCutoutPx: Int,
        bottomSystemPx: Int,
        bottomCutoutPx: Int,
        density: Float,
    ): Pair<Float, Float> {
        if (!density.isFinite() || density <= 0f) return 0f to 0f
        val topPx = insetMaxPx(topSystemPx, topCutoutPx)
        val bottomPx = insetMaxPx(bottomSystemPx, bottomCutoutPx)
        return dpToSafeDp(topPx, density) to dpToSafeDp(bottomPx, density)
    }

    /**
     * 页眉行 padding。
     *
     * 顶部 = max(配置 topDp, 顶部安全区 dp 取整)；左 / 右 / 底照抄配置；负值夹到 0。
     *
     * @param leftDp 页眉左边距 dp（`ReadBookConfig.headerPaddingLeft`）。
     * @param rightDp 页眉右边距 dp（`ReadBookConfig.headerPaddingRight`）。
     * @param topDp 页眉上边距 dp（`ReadBookConfig.headerPaddingTop`）。
     * @param bottomDp 页眉下边距 dp（`ReadBookConfig.headerPaddingBottom`）。
     * @param topSafeDp 顶部安全区 dp（状态栏 / cutout）；≤0 视为无安全区。
     */
    fun headerPadding(
        leftDp: Int,
        rightDp: Int,
        topDp: Int,
        bottomDp: Int,
        topSafeDp: Float,
    ): ChromeRowPadding = ChromeRowPadding(
        leftDp = leftDp.coerceAtLeast(0).toFloat(),
        topDp = max(topDp.coerceAtLeast(0), safeRound(topSafeDp)).toFloat(),
        rightDp = rightDp.coerceAtLeast(0).toFloat(),
        bottomDp = bottomDp.coerceAtLeast(0).toFloat(),
    )

    /**
     * 页脚行 padding。
     *
     * 底部 = max(配置 bottomDp, 底部安全区 dp 取整)；左 / 右 / 顶照抄配置；负值夹到 0。
     *
     * @param leftDp 页脚左边距 dp（`ReadBookConfig.footerPaddingLeft`）。
     * @param rightDp 页脚右边距 dp（`ReadBookConfig.footerPaddingRight`）。
     * @param topDp 页脚上边距 dp（`ReadBookConfig.footerPaddingTop`）。
     * @param bottomDp 页脚下边距 dp（`ReadBookConfig.footerPaddingBottom`）。
     * @param bottomSafeDp 底部安全区 dp（导航条）；≤0 视为无安全区。
     */
    fun footerPadding(
        leftDp: Int,
        rightDp: Int,
        topDp: Int,
        bottomDp: Int,
        bottomSafeDp: Float,
    ): ChromeRowPadding = ChromeRowPadding(
        leftDp = leftDp.coerceAtLeast(0).toFloat(),
        topDp = topDp.coerceAtLeast(0).toFloat(),
        rightDp = rightDp.coerceAtLeast(0).toFloat(),
        bottomDp = max(bottomDp.coerceAtLeast(0), safeRound(bottomSafeDp)).toFloat(),
    )

    /**
     * 页眉分隔线纵向位置（距顶 dp）：线落在页眉文字行下方。
     *
     * 行底位置 = 上边距 + 文本高 + 下边距 / 2；文本高按
     * `fontSizeSp * [LINE_HEIGHT_FACTOR]` 估算。边距 / 字号非法（负、0）时先夹 0，
     * 结果再兜底到 [MIN_LINE_Y_DP] 以上，不出现 0 或负 y。
     *
     * 非有限字号（NaN / ±Inf）入口按既有夹零口径落 0f：原实现
     * `NaN.coerceAtLeast(0f)` 比较恒 false 仍回 NaN，`Inf × 1.45 = Inf`，
     * 会把 NaN / Inf 原样带进行 y；现先 [Float.isFinite] 守卫再参与行高估算。
     *
     * @param topDp 页眉上边距 dp（已含安全区合并结果）。
     * @param fontSizeSp 槽位字号 sp（`ChromeTextStyle.fontSizeSp`）。
     * @param bottomDp 页眉下边距 dp。
     */
    fun headerLineYDp(topDp: Int, fontSizeSp: Float, bottomDp: Int): Float {
        val textHeight = finiteFontSize(fontSizeSp) * LINE_HEIGHT_FACTOR
        val y = topDp.coerceAtLeast(0).toFloat() +
            textHeight +
            bottomDp.coerceAtLeast(0).toFloat() / 2f
        return y.coerceAtLeast(MIN_LINE_Y_DP)
    }

    /**
     * 页脚分隔线纵向位置（距底 dp）：线落在页脚文字行上方。
     *
     * 距底位置 = 下边距 + 文本高 + [FOOTER_LINE_GAP_DP]；文本高按
     * `fontSizeSp * [LINE_HEIGHT_FACTOR]` 估算。非法输入先夹 0，结果兜底到
     * [MIN_LINE_Y_DP] 以上，不出现 0 或负 y。
     *
     * 非有限字号（NaN / ±Inf）入口按既有夹零口径落 0f，口径同 [headerLineYDp]：
     * 原实现 NaN 比较透传 NaN、Inf 乘积透传 Inf，现先 [Float.isFinite] 守卫。
     *
     * @param fontSizeSp 槽位字号 sp（`ChromeTextStyle.fontSizeSp`）。
     * @param bottomDp 页脚下边距 dp（已含安全区合并结果）。
     */
    fun footerLineYDp(fontSizeSp: Float, bottomDp: Int): Float {
        val textHeight = finiteFontSize(fontSizeSp) * LINE_HEIGHT_FACTOR
        val y = bottomDp.coerceAtLeast(0).toFloat() + textHeight + FOOTER_LINE_GAP_DP
        return y.coerceAtLeast(MIN_LINE_Y_DP)
    }

    /**
     * 页眉 + 页脚两行（含两条装饰线）在给定字号下占用的总高（dp，纯函数）。
     *
     * 口径：两行文本高 `2 * fontSizeSp * [LINE_HEIGHT_FACTOR]`；加上页眉 / 页脚四向
     * 边距；再加上两条装饰线厚度（`2 * lineThicknessDp`）。负边距 / 负厚度先夹 0，
     * 负字号按 0 处理；任一浮点入参为 NaN / ±Inf 同样按 0f 归一口径，不把 NaN / Inf
     * 带进总高，不产负总高。
     *
     * 分隔线开关（X118）：某行装饰线关闭时，该行线厚不计入总高——线不出线，也不该再为
     * 它预留一条线厚的占位；默认两行都可见，与接线前逐值等价。
     *
     * 数值核对：字号 12sp、四边距各 6dp、线厚 1dp、两线均开 →
     * `12 * 1.45 * 2 + 24 + 2 = 60.8dp`；任一线关 → 线厚贡献减为 0。
     *
     * @param fontSizeSp 槽位字号 sp。
     * @param headerTopDp 页眉上边距 dp。
     * @param headerBottomDp 页眉下边距 dp。
     * @param footerTopDp 页脚上边距 dp。
     * @param footerBottomDp 页脚下边距 dp。
     * @param lineThicknessDp 单条装饰线厚度 dp，默认 1dp。
     * @param headerLineVisible 页眉装饰线是否可见（配置 `showHeaderLine` ∧ 行可见）；
     *   `false` 时页眉线厚不计入占位。
     * @param footerLineVisible 页脚装饰线是否可见（配置 `showFooterLine` ∧ 行可见）；
     *   `false` 时页脚线厚不计入占位。
     */
    fun chromeRowsHeightDp(
        fontSizeSp: Float,
        headerTopDp: Float,
        headerBottomDp: Float,
        footerTopDp: Float,
        footerBottomDp: Float,
        lineThicknessDp: Float = 1f,
        headerLineVisible: Boolean = true,
        footerLineVisible: Boolean = true,
    ): Float {
        val textHeight = 2f * finiteFontSize(fontSizeSp) * LINE_HEIGHT_FACTOR
        val paddings = finiteOrZero(headerTopDp) +
            finiteOrZero(headerBottomDp) +
            finiteOrZero(footerTopDp) +
            finiteOrZero(footerBottomDp)
        val lineThickness = finiteOrZero(lineThicknessDp)
        val lines = (if (headerLineVisible) lineThickness else 0f) +
            (if (footerLineVisible) lineThickness else 0f)
        return textHeight + paddings + lines
    }

    /**
     * 页眉顶部占位（页眉模式 0「随状态栏」，纯函数，dp 取整）。
     *
     * 口径：页眉上边距与**真实状态栏高度**取 max——状态栏可见时页眉条带落在状态栏之下，
     * 顶部占位至少让出状态栏高度；状态栏高度 ≤ 0（无状态栏 / 不可用）时回落配置上边距。
     * 负值 / 非有限值（NaN、±Inf）先夹 0，不产负占位。
     *
     * 与 [headerPadding] 的分工：[headerPadding] 把配置上边距与顶部安全区（状态栏 / cutout）
     * 取 max；本函数是模式 0 下「按真实状态栏高度」收口的纯计算口，供装配层把系统 inset
     * 折算的状态栏高度 dp 灌入。
     *
     * @param configuredTopDp 配置侧页眉上边距 dp（`ReadBookConfig.headerPaddingTop`）。
     * @param statusBarHeightDp 真实状态栏高度 dp（系统 inset 折算；≤0 / 非有限视为无状态栏）。
     * @return 非负整数 dp 页眉顶部占位。
     */
    fun headerTopWithStatusBarDp(configuredTopDp: Int, statusBarHeightDp: Float): Int {
        val configured = configuredTopDp.coerceAtLeast(0)
        val statusBar = if (statusBarHeightDp.isFinite()) {
            statusBarHeightDp.coerceAtLeast(0f)
        } else {
            0f
        }
        return max(configured, statusBar.roundToInt())
    }

    /**
     * 按可用高度反推放得下的槽位字号 sp（纯函数，纯 JVM）。
     *
     * 从 [preferredSp] 起按 1sp 步进下压，直到 [chromeRowsHeightDp] 不超过
     * [availableHeightDp]，或压到下限 [minSp]（默认 9sp）触底；触底后即使仍放不下
     * 也不再向下越界。
     *
     * 兜底规则：
     *  - `availableHeightDp <= 0` 或 `preferredSp <= 0`：非法输入，回落
     *    `minSp.coerceAtLeast(1f)`；两者为 NaN / ±Inf 时同一兜底分支（原实现
     *    NaN 比较恒 false 会绕过兜底进入降档循环，+Inf 字号在循环里逐次减 1sp
     *    仍为 Inf，无法触底）。
     *  - [minSp] 非有限值：回落既有默认下限 [MIN_CHROME_FONT_SP]，不沿用非法值。
     *  - [preferredSp] 已在 [minSp] 以下：原样返回（配置侧极小值不被本层改写）。
     *  - 放得下：原样返回 [preferredSp]，普通屏行为 0 变化。
     *
     * @param preferredSp 配置侧期望字号 sp（`ReadTipConfig.tipTextSize` 归一结果）。
     * @param availableHeightDp 页眉 + 页脚两行可用总高 dp（壳层可用高度扣减正文区 / 底栏后传入）。
     * @param headerTopDp 页眉上边距 dp。
     * @param headerBottomDp 页眉下边距 dp。
     * @param footerTopDp 页脚上边距 dp。
     * @param footerBottomDp 页脚下边距 dp。
     * @param minSp 字号下限 sp，默认 9sp。
     */
    fun fitFontSizeSp(
        preferredSp: Float,
        availableHeightDp: Float,
        headerTopDp: Float,
        headerBottomDp: Float,
        footerTopDp: Float,
        footerBottomDp: Float,
        minSp: Float = MIN_CHROME_FONT_SP,
    ): Float {
        val floor = if (minSp.isFinite()) minSp.coerceAtLeast(1f) else MIN_CHROME_FONT_SP
        if (!availableHeightDp.isFinite() || availableHeightDp <= 0f ||
            !preferredSp.isFinite() || preferredSp <= 0f
        ) return floor
        if (preferredSp < floor) return preferredSp

        var size = preferredSp
        while (size > floor) {
            if (chromeRowsHeightDp(
                    fontSizeSp = size,
                    headerTopDp = headerTopDp,
                    headerBottomDp = headerBottomDp,
                    footerTopDp = footerTopDp,
                    footerBottomDp = footerBottomDp,
                ) <= availableHeightDp
            ) {
                return size
            }
            size -= 1f
        }
        return floor
    }

    /**
     * 装饰线厚度 dp → 像素口径（纯函数，委托 [safeThicknessPx]）。
     *
     * 口径与生产在用的 [safeThicknessPx] 完全一致：`max(1f, thicknessDp × density)`，
     * `thicknessDp <= 0` 或 `density <= 0`（未初始化 / 异常输入）兜底返回 `1f`（hairline）；
     * 高密度下按 density 等比放大，1dp@3x 仍 = 3px，不被压成固定 1px。
     *
     * W47 收敛：本件旧实现仅在厚度侧 `coerceAtLeast(0f)`、与生产口径重复一份；
     * 现统一委托 [safeThicknessPx]，签名冻结、生产路径返回值逐值不变。
     *
     * @param thicknessDp 线厚 dp（默认契约 1dp）。
     * @param density 屏幕密度；≤0 时按 hairline 1px 兜底。
     */
    fun lineWidthPx(thicknessDp: Float, density: Float): Float =
        safeThicknessPx(thicknessDp, density)

    // ---- W7-D：常驻底栏底部占位（页脚浮层避让 60dp 条带），纯 JVM 纯函数 ----

    /**
     * 常驻底栏在底部竖向占用的高度（dp，纯 JVM，可离线单测）。
     *
     * 依据（`origin/bc-1210` 实测行号）：
     *  - 展开态：`InkTokens.kt:127` `BOTTOM_BAR_HEIGHT = 60.dp`；底栏由
     *    `InkReaderShell.kt:180-190` 最顶层 `Box(align = BottomCenter)` 内的
     *    `InkBottomBar(...)` 装配，`InkBottomBar.kt:66-70` 为不透明 `bgSurface` 条带，
     *    绘在页眉页脚浮层之上。
     *  - 收起态：`InkBottomBar.kt:56-63`（`InkBottomBar.kt:60` 硬编码 `4.dp`）金色细线。
     *  - `InkShellState.kt:40` `barVisible` 初值 `true`；当前 wiring 无 toggle 调用方
     *    （`toggleBar` / `showBar` 仅见于 STATE 自身），展开态是当前唯一可达态。
     *
     * 口径：
     *  - [barVisible] = true：预留 = [barHeightDp]（即 60dp 来源）；负值 / 非有限值
     *    （NaN、±Inf）夹到 0，不产负占位。
     *  - [barVisible] = false：预留 = [collapsedDp]（默认 4dp 金线）；负值 / 非有限值
     *    同样夹到 0。
     *
     * 注意：本函数只裁决「底栏自身占多高」，不与导航条 / 手势条安全区合并；合并规则见
     * [footerBottomWithBarDp]。
     *
     * @param barVisible 底栏是否展开（`InkShellState.barVisible`）。
     * @param barHeightDp 展开态底栏高度 dp（`InkTokens.BOTTOM_BAR_HEIGHT` 折算）。
     * @param collapsedDp 收起态金线高度 dp，默认 4f。
     * @return 非负 dp 预留高度。
     */
    fun chromeBottomReserveDp(
        barVisible: Boolean,
        barHeightDp: Float,
        collapsedDp: Float = COLLAPSED_BAR_HEIGHT_DP,
    ): Float {
        val raw = if (barVisible) barHeightDp else collapsedDp
        if (!raw.isFinite()) return 0f
        return raw.coerceAtLeast(0f)
    }

    /**
     * 页脚行最终下边距（dp，纯 JVM，可离线单测）：安全区与底栏预留**叠加**，不取 max。
     *
     * 依据：页脚浮层 `InkChromeOverlay.kt:45-58`（本地副本 `InkChromeOverlay.kt:96-107`）
     * 页脚 Row `align(BottomCenter)`，底部仅由 `footerPadding.bottomDp` 内缩；常驻底栏
     * 60dp 不透明条（`InkTokens.kt:127`、`InkBottomBar.kt:66-70`）绘在浮层之上，页脚条带
     * 落在屏底 60dp 内被整条盖住。
     *
     * **为什么加而不是 max**：底栏（常驻工具栏）与导航条 / 手势条安全区是两段**独立占位**——
     * 系统栏安全区避让的是屏底手势 / 导航条，底栏条带自身还要再避让一段高度；二者轴向叠加，
     * 互不替代。若取 `max(安全区, 底栏)`：当安全区为 0（多数手势导航机型）时底栏高度尚可
     * 保留；一旦安全区 > 0，max 会把底栏预留吞进安全区一侧，页脚重新落进 60dp 条带内被遮。
     * 故公式为 `max(配置下边距, 安全区 dp) + 底栏预留 dp`，总和四舍五入到整数 dp（.5 向上）。
     *
     * 非法输入归一：任一参数为负值或非有限值（NaN、±Inf）按 0 处理；不产负下边距。
     *
     * @param configuredBottomDp 配置侧页脚下边距 dp（`ReadBookConfig.footerPaddingBottom`）。
     * @param safeBottomDp 底部安全区 dp（导航条 / 手势条，`safeInsetsDp` 底路）；≤0 / 非有限视为无安全区。
     * @param reserveDp 底栏预留 dp（[chromeBottomReserveDp] 结果）；≤0 / 非有限视为无底栏。
     * @return 非负整数 dp 页脚下边距。
     */
    fun footerBottomWithBarDp(
        configuredBottomDp: Int,
        safeBottomDp: Float,
        reserveDp: Float,
    ): Int {
        val configured = configuredBottomDp.coerceAtLeast(0)
        val safe = if (safeBottomDp.isFinite()) safeBottomDp.coerceAtLeast(0f) else 0f
        val reserve = if (reserveDp.isFinite()) reserveDp.coerceAtLeast(0f) else 0f
        val base = configured.toFloat().coerceAtLeast(safe)
        return (base + reserve).roundToInt()
    }

    /** 安全区 dp 归一：负 → 0，再四舍五入到整数 dp（不落半像素边距）。 */
    private fun safeRound(safeDp: Float): Int = safeDp.coerceAtLeast(0f).roundToInt()

    /** 非有限字号（NaN / ±Inf）按既有夹零口径落 0f；有限负值仍由 [coerceAtLeast] 夹 0。 */
    private fun finiteFontSize(fontSizeSp: Float): Float =
        if (fontSizeSp.isFinite()) fontSizeSp.coerceAtLeast(0f) else 0f

    /** 非有限尺寸 / 厚度（NaN / ±Inf）按既有夹零口径落 0f；有限负值仍由 [coerceAtLeast] 夹 0。 */
    private fun finiteOrZero(value: Float): Float =
        if (value.isFinite()) value.coerceAtLeast(0f) else 0f
}
