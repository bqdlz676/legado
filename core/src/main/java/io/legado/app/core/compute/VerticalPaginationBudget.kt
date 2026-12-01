package io.legado.app.core.compute

import kotlin.math.ceil
import kotlin.math.floor

/**
 * 竖排列高预算与分页决策（纯函数内核，零 Android 依赖）。
 *
 * 为什么归 core：每页可容纳字数、分页切点是给定列数 / 列高 / 字号 / 行距 / 留白 /
 * 悬挂占位 / 插图占格后的几何与余量计算，不触碰平台 `Paint` / `View`、不读皮肤与字号谱系；
 * 字形墨色、列宽、字距整层后置，本件只出「每页几格、切点落在哪、是否需要挤压、是否不可解」
 * 的决策数据，供分页引擎·竖排模式接线层逐列消费。
 *
 * 〔单位口径〕格（一字身 = 1 格），与 [VerticalPunctuationPolicy] 的栅格格口径一致，
 * 不做 px / dp / sp 换算；px→格的字号锚点见 [REF_BODY_FONT_SIZE_PX]。决策序列与原文
 * 逐字对齐，不允许静默丢字符：无法合法落格的内容走 [VerticalPaginationResult.Unresolvable]
 * 并带非空原因，由上层回排流程显式消费。
 *
 * 〔衔接点〕
 * - 与 W14 [VerticalPunctuationPolicy]：悬挂 / 压缩省下的格数由其 `CharDecision.Suspended`
 *   与 `Compressed.savedCells` 汇总后经 [VerticalPageSpec.hangingSavedCells] 传入；本件
 *   不重复判标点角色。
 * - 与 W26 [ChapterSplitContract]：章节边界与段落切点归章节切分层；本件只在给定一章正文
 *   内部出页级切点，不跨章归并、不在句中造章边界。
 * - 渲染接线：列序（右起左行）、插图绕排、注音小字位、x/y 坐标缓存归接线层另单，本件不出坐标。
 */
object VerticalPaginationBudget {

    /**
     * 基准正文字号（px）：栅格一格对应的字身尺寸锚点。
     *
     * 依据：规格切片-09《阅读页竖排》正文 18sp；本内核不持有 sp→px 换算，接线层把生产字号
     * 折算成 px 后传入，格数 = 字号 / 本基准 × 行距系数。基准集中此处定义，分支里不散落魔法字号。
     */
    const val REF_BODY_FONT_SIZE_PX: Float = 18f

    /**
     * 行距压缩下限（系数，相对字号）。
     *
     * 依据：传统竖排行距低于 0.85 字身时，上下字身笔画相触，列内墨团连成一片不可读；
     * 内核压到此值即止，继续塞不下就走 [VerticalPaginationResult.Unresolvable]，
     * 交上层放大栏宽 / 缩字号 / 拆分，不在本件内静默牺牲可读性。
     */
    const val MIN_LINE_SPACING_RATIO: Float = 0.85f

    /**
     * 浮点比较容差（格）：余量 / 池上限比较用。
     *
     * 依据：格数由字号、行距、留白相除得到，累计浮点误差约 1e-6 量级；留此容差避免
     * 「恰好塞下」被误判成溢出，也避免差零点几格被当成可塞下。
     */
    const val SQUEEZE_EPSILON: Float = 1e-6f

    /**
     * 对一段正文出竖排分页决策。
     *
     * 校验顺序：空文本闸 → 几何合法性闸（列数 / 列高 / 字号 / 留白）→ 规格数据闸
     * （行距系数 / 悬挂省格 / 插图占格）→ 插图超列闸 → 逐页走格求解。任一非法维度
     * 落封闭 sealed 分支，禁 `null` 兜底、禁默认值静默降级。
     *
     * @param text 待分页正文；空串返回 [VerticalPaginationResult.InsufficientData]，不抛异常。
     * @param spec 列数 / 列高 / 字号 / 行距 / 留白 / 悬挂占位 / 插图占格规格。
     * @return 四态互斥结果：正常分页 / 挤压塞下 / 不可解 / 数据不足。
     */
    fun plan(
        text: CharSequence,
        spec: VerticalPageSpec,
    ): VerticalPaginationResult {
        if (text.isEmpty()) {
            return VerticalPaginationResult.InsufficientData(
                "正文为空：无字符可分页，须上层先补章节正文后再排",
            )
        }
        if (spec.columnsPerPage <= 0) {
            return VerticalPaginationResult.Unresolvable(
                offset = -1,
                reason = "每页列数为 ${spec.columnsPerPage}（≤ 0），几何非法，无法出页容量；须上层回传有效列数",
            )
        }
        if (spec.columnHeightCells <= 0) {
            return VerticalPaginationResult.Unresolvable(
                offset = -1,
                reason = "列高为 ${spec.columnHeightCells} 格（≤ 0），纵列无可用格位；须上层回传有效列高",
            )
        }
        if (spec.fontSizePx <= 0f) {
            return VerticalPaginationResult.Unresolvable(
                offset = -1,
                reason = "字号为 ${spec.fontSizePx}px（≤ 0），无法折算字身占格；须上层回传有效字号",
            )
        }
        if (spec.lineSpacingRatio <= 0f) {
            return VerticalPaginationResult.InsufficientData(
                "行距系数为 ${spec.lineSpacingRatio}（≤ 0），规格数据非法；须上层回传正行距系数",
            )
        }
        if (spec.headerFooterCells < 0f) {
            return VerticalPaginationResult.Unresolvable(
                offset = -1,
                reason = "页眉页脚留白为 ${spec.headerFooterCells} 格（负），几何非法；留白只允许非负",
            )
        }
        if (spec.hangingSavedCells < 0f) {
            return VerticalPaginationResult.InsufficientData(
                "悬挂占位省格为 ${spec.hangingSavedCells}（负），与 W14 标点决策汇总口径不符；须上层回传非负省格数",
            )
        }
        spec.imageOccupiedCells.forEachIndexed { index, cells ->
            if (cells < 0f) {
                return VerticalPaginationResult.InsufficientData(
                    "第 $index 张插图占格为 $cells（负），插图尺寸数据非法；须上层回传非负占格",
                )
            }
        }

        val usablePerColumn = spec.columnHeightCells - spec.headerFooterCells
        if (usablePerColumn <= 0f) {
            return VerticalPaginationResult.Unresolvable(
                offset = -1,
                reason = "页眉页脚留白 ${spec.headerFooterCells} 格已吃掉整列 ${spec.columnHeightCells} 格，正文无可用格位",
            )
        }

        spec.imageOccupiedCells.forEachIndexed { index, cells ->
            if (cells > usablePerColumn + SQUEEZE_EPSILON) {
                return VerticalPaginationResult.Unresolvable(
                    offset = index,
                    reason = "第 $index 张插图占格 $cells 超过单列可用高 $usablePerColumn 格（图比整列还高）；" +
                        "竖排插图沿纵列占高，须上层缩图 / 改跨列布局后再排",
                )
            }
        }

        // 每字实占格：基准字号单倍行距记 1 格；字号放大、行距加宽按比例占更多格。
        val charCells = (spec.fontSizePx / REF_BODY_FONT_SIZE_PX) * spec.lineSpacingRatio
        val charsPerColumn = floor(usablePerColumn / charCells).toInt()
        if (charsPerColumn <= 0) {
            return VerticalPaginationResult.Unresolvable(
                offset = -1,
                reason = "单列可用 $usablePerColumn 格，单字占 $charCells 格，一列放不下一个字；须上层缩字号 / 加列高",
            )
        }
        val charsPerPageNatural = spec.columnsPerPage * charsPerColumn

        val totalImageCells = spec.imageOccupiedCells.sum()
        val naturalPages = ceil((text.length + totalImageCells) / charsPerPageNatural.toDouble())
            .toInt()
            .coerceAtLeast(1)
        if (spec.imageOccupiedCells.size > naturalPages) {
            return VerticalPaginationResult.Unresolvable(
                offset = spec.imageOccupiedCells.size,
                reason = "插图 ${spec.imageOccupiedCells.size} 张超过自然页数 $naturalPages，每张图至少占一页格位；" +
                    "须上层合并图位 / 拆分章节后再排",
            )
        }

        // 行距压缩池：系数从当前值压到 [MIN_LINE_SPACING_RATIO]，每列可多排的字数。
        val spacingBoostPerPage = if (spec.lineSpacingRatio > MIN_LINE_SPACING_RATIO) {
            charsPerColumn * spec.columnsPerPage *
                (spec.lineSpacingRatio / MIN_LINE_SPACING_RATIO - 1f)
        } else {
            0f
        }

        return walkPages(
            text = text,
            charsPerPageNatural = charsPerPageNatural,
            spacingBoostPerPage = spacingBoostPerPage,
            hangingPool = spec.hangingSavedCells,
            imageCells = spec.imageOccupiedCells,
        )
    }

    /**
     * 逐页走格：每页先按自然容量排字；仅当「把剩余内容全压回本页」的缺口在两池覆盖内时，
     * 才吃行距压缩池 + 悬挂省格池把本页撑成挤压页；救不回则自然折到下一页，本页只装自然容量。
     * 两池耗尽且本页自然容量为 0 仍有字符未落格时，回 [VerticalPaginationResult.Unresolvable]。
     *
     * 插图按出现顺序依次落到各页，每页承担下一张图的占格；图旁绕排与跨列插图归接线层。
     */
    private fun walkPages(
        text: CharSequence,
        charsPerPageNatural: Int,
        spacingBoostPerPage: Float,
        hangingPool: Float,
        imageCells: List<Float>,
    ): VerticalPaginationResult {
        val breaks = mutableListOf<Int>()
        val squeezedAt = mutableListOf<Int>()
        var hangingLeft = hangingPool
        var start = 0
        var imageIndex = 0
        var page = 0

        while (start < text.length) {
            var capacity = charsPerPageNatural.toFloat()
            if (imageIndex < imageCells.size) {
                capacity -= imageCells[imageIndex]
            }

            val remaining = text.length - start
            var boosted = false

            if (remaining > capacity + SQUEEZE_EPSILON) {
                val shortfall = remaining - capacity
                val fromSpacing = minOf(shortfall, spacingBoostPerPage)
                val afterSpacing = shortfall - fromSpacing
                val fromHanging = if (afterSpacing > SQUEEZE_EPSILON) {
                    minOf(afterSpacing, hangingLeft)
                } else {
                    0f
                }
                val covered = fromSpacing + fromHanging

                if (covered + SQUEEZE_EPSILON >= shortfall) {
                    // 缺口两池可覆盖：挤压回本页，记录本页为挤压页。
                    hangingLeft -= fromHanging
                    capacity += covered
                    boosted = true
                }
                // 救不回：不挤压，本页按自然容量装，余下内容折到下一页。
            }

            val take = floor(capacity).toInt().coerceAtLeast(0)
            if (take <= 0) {
                // 防死循环兜底：容量为 0 仍有字符未落格，不可解并带当前下标。
                return VerticalPaginationResult.Unresolvable(
                    offset = start,
                    reason = "第 ${page + 1} 页可用容量为 0，字符无法落格；须上层复核字号 / 留白 / 插图占格",
                )
            }
            val end = minOf(text.length, start + take)

            breaks += end
            if (boosted) {
                squeezedAt += page
            }
            start = end
            imageIndex += 1
            page += 1
        }

        return if (squeezedAt.isEmpty()) {
            VerticalPaginationResult.Paged(pages = breaks.size, breaks = breaks)
        } else {
            VerticalPaginationResult.Squeezed(pages = breaks.size, squeezedAt = squeezedAt)
        }
    }
}

/**
 * 竖排分页规格（不可变纯数据；判定函数只读它，不就地改任何字段）。
 *
 * @param columnsPerPage 每页纵列数（竖排右起左行，列序归接线层）；非正数属非法几何。
 * @param columnHeightCells 每列格数（纵向字身格，已扣页面外框，未扣页眉页脚留白）。
 * @param fontSizePx 正文字号（px）；非正数属非法几何。
 * @param lineSpacingRatio 行距系数（1.0 = 单倍字身高）；非正数属规格数据非法。
 * @param headerFooterCells 页眉 / 页脚留白（格，非负）。
 * @param hangingSavedCells 本段悬挂 / 压缩标点累计省下的格数（由 W14 决策汇总，非负）。
 * @param imageOccupiedCells 插图各占格（按正文出现顺序）；负值属数据非法，超单列高属不可解。
 */
data class VerticalPageSpec(
    val columnsPerPage: Int,
    val columnHeightCells: Int,
    val fontSizePx: Float,
    val lineSpacingRatio: Float,
    val headerFooterCells: Float,
    val hangingSavedCells: Float,
    val imageOccupiedCells: List<Float>,
)

/**
 * 竖排分页决策封闭结果：正常分页 / 挤压塞下 / 不可解 / 数据不足 四态互斥，禁 `null`。
 *
 * 视觉样式不在本件：挤压后的行距实际取值、悬挂偏移、插图占位框由后置皮肤 / 接线层按决策类型取值。
 */
sealed class VerticalPaginationResult {

    /**
     * 正常分页：自然容量即可塞下，未动用行距压缩与悬挂省格。
     *
     * @param pages 总页数（≥1）。
     * @param breaks 逐页结束字符下标（不含）；相邻切点首尾相接、不重叠、不漏字符，末点 = 正文长度。
     */
    data class Paged(
        val pages: Int,
        val breaks: List<Int>,
    ) : VerticalPaginationResult()

    /**
     * 挤压塞下：部分页溢出量经压缩行距或动用悬挂省格后塞下；可读性已逼近下限，上层应记录挤压档位。
     *
     * @param pages 总页数（≥1）。
     * @param squeezedAt 动用挤压的页下标（0 起始，升序）；未挤压的页不在此列。
     */
    data class Squeezed(
        val pages: Int,
        val squeezedAt: List<Int>,
    ) : VerticalPaginationResult()

    /**
     * 不可解：几何非法、插图超列、两池耗尽仍溢出；上层必须走提示 / 人工回排分支，
     * 不得把本态解释为「已分页」。
     *
     * @param offset 问题定位下标：几何全局问题记 -1；插图问题记插图序号；溢出记字符下标。
     * @param reason 不可解原因（中文短句，含数值与处置方向，可直接展示核对）。
     */
    data class Unresolvable(
        val offset: Int,
        val reason: String,
    ) : VerticalPaginationResult()

    /**
     * 数据不足 / 规格非法：空正文、行距系数非正、悬挂省格为负、插图占格为负；
     * 上层须先补数据再排，不得猜默认位置兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : VerticalPaginationResult()
}
