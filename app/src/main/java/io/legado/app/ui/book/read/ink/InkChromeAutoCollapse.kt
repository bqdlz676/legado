package io.legado.app.ui.book.read.ink

/**
 * 自适应页眉 / 页脚收起裁决（阶段三 W72，纯 JVM 纯函数，不触 Compose / Android / 时钟 / 随机数）。
 *
 * 背景（H23「页眉页脚压正文」在本线壳内的兜底方案）：
 * 主桶页眉 / 页脚是浮层，不吃正文排版区，跨线不可修；分屏 / 小窗 + 大字号下正文只剩
 * 2.4–3.0 行（`patch252-w61-floor/保底对照.csv` edge 档 6 格）。本件给本线壳内一条退路：
 * 正文可用高度不够时，按「先收页脚 → 再收页眉」的档位自动收起 chrome 浮层；**不动引擎排版区**。
 *
 * 三档判定（[autoCollapsePlan]，开关 [autoCollapse] 打开时生效）：
 *  1. 两行都保留：正文可容行数 ≥ [bodyMinLines]（默认 12）；
 *  2. 先收页脚：页脚按离栏 6dp 口径（对比接栏 66dp）重算，仍够则只收页脚；
 *  3. 再收页眉：页脚收起后仍不够，再收页眉；
 *  4. 收到只剩正文仍不够：[CollapseReason.NO_ROOM]，两者都收，[ChromeCollapsePlan.note]
 *     写「已到极限」，**不抛异常**。
 *
 * 默认关闭：[autoCollapse] 默认 `false` —— 行为与今天完全一致（页眉页脚均保留），不进入
 * 档位计算；打开只差把这个尾部形参的默认值改为 `true`（或由配置侧传入 `true`）。接线点在壳层
 * 装配处，本件只出裁决结果，不自动接线、不改浮层显隐。
 *
 * 边界：本件不消除浮层与正文首行带的叠压关系——那是 H23，跨线未修（需引擎可见高口径配合，
 * 见 `patch252-w38-h18-crossline`）；根因与残余口径见交付桶《未闭合.md》。
 */
internal object InkChromeAutoCollapse {

    /** 正文保底可见行数（[autoCollapsePlan] 默认）：任一屏至少应露出的正文行数。 */
    internal const val DEFAULT_BODY_MIN_LINES: Int = 12

    /** 页脚收起后底部占位 dp（离栏口径；对比接栏展开态 66dp = 6 + 60 底栏）。 */
    internal const val FOOTER_COLLAPSED_ROWS_DP: Float = 6f

    /** 页眉收起后占位 dp（默认 0 = 完全隐藏；预留形参供壳层保留一条金线时覆盖）。 */
    internal const val HEADER_COLLAPSED_ROWS_DP: Float = 0f

    /**
     * 裁决档位。
     */
    enum class CollapseReason {
        /** 页眉页脚都保留：正文可容行数达标。 */
        KEEP_BOTH,

        /** 收起页脚：页脚按离栏 6dp 重算后达标，页眉保留。 */
        COLLAPSE_FOOTER,

        /** 再收页眉：页脚收起后仍不足，页眉一并收起。 */
        COLLAPSE_HEADER,

        /** 已到极限：页眉页脚都收起后正文仍不足保底行数；不抛异常。 */
        NO_ROOM,
    }

    /**
     * 收起裁决结果（纯数据，不可变）。
     *
     * @param footerVisible 页脚是否保留可见；`false` = 本档应收起页脚。
     * @param headerVisible 页眉是否保留可见；`false` = 本档应收起页眉。
     * @param reason 裁决档位（见 [CollapseReason]）。
     * @param bodyLinesFitted 当前档位（收起后）正文可容行数，非负；输入非法时按 0 计。
     * @param note 补充说明：NO_ROOM / 兜底口径；默认空串。
     */
    data class ChromeCollapsePlan(
        val footerVisible: Boolean,
        val headerVisible: Boolean,
        val reason: CollapseReason,
        val bodyLinesFitted: Float,
        val note: String = "",
    )

    /**
     * 按可用高度裁决页眉 / 页脚是否自动收起（纯函数，纯 JVM，可离线单测）。
     *
     * 档位口径（正文可容行数 = 正文可用 dp / [lineHeightDp]，可用高度负值夹 0）：
     *  - 两行都留：`bodyAvail = viewHeightDp − headerRowsDp − footerRowsDp`；
     *  - 收页脚：`bodyAvail′ = viewHeightDp − headerRowsDp − footerCollapsedRowsDp`
     *    （离栏 6dp，而非接栏 66dp）；
     *  - 再收页眉：`bodyAvail″ = viewHeightDp − headerCollapsedRowsDp − footerCollapsedRowsDp`；
     *  - 三档都不达标 → [CollapseReason.NO_ROOM]，两者都收。
     *
     * 非法输入归一：高度 / 行高为 NaN、±Inf 或负值 → 夹 0；[bodyMinLines] ≤ 0 → 按 0 计
     * （无收起需求）；行高非法按 1dp/行兜底，不产除零、不抛异常。
     *
     * @param viewHeightDp 视口整页高度 dp（扣系统栏后可用高）。
     * @param headerRowsDp 页眉可见时整行占用 dp（含上下边距与文本高）。
     * @param footerRowsDp 页脚可见时整行占用 dp（接栏展开口径，含 66dp 下边距）。
     * @param bodyMinLines 保底可见行数，默认 [DEFAULT_BODY_MIN_LINES] 12；传 14 对齐保底对照表阈值。
     * @param lineHeightDp 正文单行高 dp（20sp × 倍率 × 1.45 口径）。
     * @param footerCollapsedRowsDp 页脚收起后占位 dp，默认 [FOOTER_COLLAPSED_ROWS_DP] 6f。
     * @param headerCollapsedRowsDp 页眉收起后占位 dp，默认 [HEADER_COLLAPSED_ROWS_DP] 0f。
     * @param autoCollapse 总开关，默认 `false`：false = 行为与今天完全一致（两行都留），
     *        不进入档位计算；true = 按上述三档裁决。打开只差改这个默认值。
     */
    fun autoCollapsePlan(
        viewHeightDp: Float,
        headerRowsDp: Float,
        footerRowsDp: Float,
        bodyMinLines: Int = DEFAULT_BODY_MIN_LINES,
        lineHeightDp: Float,
        footerCollapsedRowsDp: Float = FOOTER_COLLAPSED_ROWS_DP,
        headerCollapsedRowsDp: Float = HEADER_COLLAPSED_ROWS_DP,
        autoCollapse: Boolean = false,
    ): ChromeCollapsePlan {
        // 开关关闭：现状原样返回，行为 0 变化。
        if (!autoCollapse) {
            return ChromeCollapsePlan(
                footerVisible = true,
                headerVisible = true,
                reason = CollapseReason.KEEP_BOTH,
                bodyLinesFitted = linesFit(viewHeightDp, headerRowsDp, footerRowsDp, lineHeightDp),
                note = "autoCollapse=false：现状保留页眉页脚",
            )
        }

        val minLines = bodyMinLines.coerceAtLeast(0)
        val keepLines = linesFit(viewHeightDp, headerRowsDp, footerRowsDp, lineHeightDp)
        if (keepLines >= minLines) {
            return ChromeCollapsePlan(true, true, CollapseReason.KEEP_BOTH, keepLines)
        }

        val footerOnlyLines = linesFit(viewHeightDp, headerRowsDp, footerCollapsedRowsDp, lineHeightDp)
        if (footerOnlyLines >= minLines) {
            return ChromeCollapsePlan(false, true, CollapseReason.COLLAPSE_FOOTER, footerOnlyLines)
        }

        val bothLines = linesFit(viewHeightDp, headerCollapsedRowsDp, footerCollapsedRowsDp, lineHeightDp)
        if (bothLines >= minLines) {
            return ChromeCollapsePlan(false, false, CollapseReason.COLLAPSE_HEADER, bothLines)
        }

        return ChromeCollapsePlan(
            footerVisible = false,
            headerVisible = false,
            reason = CollapseReason.NO_ROOM,
            bodyLinesFitted = bothLines,
            note = "已到极限：页眉页脚均收起后正文仍不足 $minLines 行",
        )
    }

    /**
     * 正文可容行数：可用高夹 0 后除以行高；行高非法按 1dp/行兜底；非法高度夹 0。
     */
    private fun linesFit(
        viewHeightDp: Float,
        chromeRowsDp: Float,
        footerRowsDp: Float,
        lineHeightDp: Float,
    ): Float {
        val view = if (viewHeightDp.isFinite()) viewHeightDp.coerceAtLeast(0f) else 0f
        val chrome = if (chromeRowsDp.isFinite()) chromeRowsDp.coerceAtLeast(0f) else 0f
        val footer = if (footerRowsDp.isFinite()) footerRowsDp.coerceAtLeast(0f) else 0f
        val line = if (lineHeightDp.isFinite() && lineHeightDp > 0f) lineHeightDp else 1f
        val avail = (view - chrome - footer).coerceAtLeast(0f)
        return avail / line
    }
}
