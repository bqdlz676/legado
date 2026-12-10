package io.legado.app.ui.code

/**
 * 制表符列号映射器：纯函数、零平台依赖，把原文逐码点映射到行内显示列与软换行后的可视行号，
 * 并把制表宽度非法 / 超上限、空文本、文本超硬上限、列宽上限非正、可视行数超上限六类边界
 * 落成 sealed 拒绝分支。
 *
 * 为什么存在：编辑器壳需要一个不依赖 `TextView` / 绘制度量的纯口径内核，先算「每个码点落在
 * 第几列、第几可视行、最大列是多少、共多少可视行」，再接绘制与选区换算；映射规则固定为确定性
 * 函数，同输入恒得同输出，坐标顺序只按原文阅读序，不依赖任何 hash 遍历序。
 *
 * 口径固定：
 * - 制表符 `\t` 按「下一个制表位」推进（列方向取 tabWidth 倍数的下一档），不按固定字节数展开；
 * - 宽字符（CJK / 全角 / 谚文等）记 2 列，非间距组合附加字符记 0 列，其余记 1 列；
 * - 软换行在列宽上限处断行，可视行号从 0 连续编号；`softWrap = false` 时超宽不断行；
 * - 按码点迭代，代理对与组合字符不拆成两条坐标；换行符推进行号但不占坐标单元。
 *
 * 与同包 `CodeWrapper` 分工（W22）：后者把制表符先展开成空格串、再按空白断点贪心折行并输出
 * 折后文本；本件保留原码点、直接在坐标层推进制表位，断行按列宽上限逐码点进行，不产出折后文本。
 */
object TabColumnMapper {

    /**
     * 映射入口：校验阈值配置与输入边界，合法则产出已映射坐标表，非法落 [TabColumnState.Rejected]。
     *
     * 校验顺序固定：制表宽度闸 → 列宽上限闸 → 制表宽度上限闸 → 空文本闸 → 文本长度闸 →
     * 逐码点映射（可视行数闸在断行时触发）；任一非法维度落封闭 sealed 分支，不抛裸异常、
     * 不补默认坐标、不在多类边界间静默取其一。
     *
     * @param source 待映射原文。
     * @param config 阈值配置，缺省取 [TabColumnConfig.default]。
     * @return 已映射 / 拒绝两态之一。
     */
    fun map(source: String, config: TabColumnConfig = TabColumnConfig.default): TabColumnState {
        if (config.tabWidth <= 0) {
            return TabColumnState.Rejected(
                reason = TabColumnRejectReason.TAB_WIDTH_NON_POSITIVE,
                detail = "制表宽度 ${config.tabWidth} 非正：制表档必须 ≥ 1 列",
            )
        }
        if (config.maxColumns <= 0) {
            return TabColumnState.Rejected(
                reason = TabColumnRejectReason.COLUMN_LIMIT_NON_POSITIVE,
                detail = "列宽上限 ${config.maxColumns} 非正：每行容量必须 ≥ 1 列",
            )
        }
        if (config.tabWidth > config.maxTabWidth) {
            return TabColumnState.Rejected(
                reason = TabColumnRejectReason.TAB_WIDTH_OVER_LIMIT,
                detail = "制表宽度 ${config.tabWidth} 超过上限 ${config.maxTabWidth} 列",
            )
        }
        if (source.isEmpty()) {
            return TabColumnState.Rejected(
                reason = TabColumnRejectReason.EMPTY_TEXT,
                detail = "文本为空：无码点可映射，不产出坐标表",
            )
        }

        val codePointCount = source.codePointCount(0, source.length)
        if (codePointCount > config.maxTextLength) {
            return TabColumnState.Rejected(
                reason = TabColumnRejectReason.TEXT_OVER_LENGTH_LIMIT,
                detail = "文本 $codePointCount 个码点超过硬上限 ${config.maxTextLength}；" +
                    "不逐码点继续映射，整段退回",
            )
        }

        val cells = mutableListOf<TabColumnCell>()
        var column = 0
        var visualLine = 0
        var logicalLine = 0
        var maxColumn = 0
        var lastBaseColumn = 0
        var postTabLanding: Int? = null

        var index = 0
        while (index < source.length) {
            val codePoint = source.codePointAt(index)
            val charCount = Character.charCount(codePoint)

            if (codePoint == '\n'.code) {
                // 换行符：推进逻辑行与可视行，不占坐标单元。
                val lineBreak = ensureLineRoom(config, visualLine)
                if (lineBreak is TabColumnState.Rejected) return lineBreak
                logicalLine += 1
                visualLine += 1
                column = 0
                postTabLanding = null
                index += charCount
                continue
            }

            val width = codePointWidth(codePoint)

            if (codePoint == '\t'.code) {
                val outcome = placeTab(codePoint, config, visualLine, column, cells)
                val rejected = outcome.rejected
                if (rejected != null) return rejected
                column = outcome.landing
                postTabLanding = outcome.landing
                visualLine = outcome.visualLine
                maxColumn = maxOf(maxColumn, column)
                index += charCount
                continue
            }

            if (width == 0) {
                // 非间距 / 包围附加字符贴在前一基字列，不另占列，列游标不推进。
                cells.add(TabColumnCell(codePoint = codePoint, displayColumn = lastBaseColumn, visualLine = visualLine))
                maxColumn = maxOf(maxColumn, lastBaseColumn)
                index += charCount
                continue
            }

            val postTab = postTabLanding
            val placedColumn = if (postTab != null) {
                postTabLanding = null
                // 制表落点后的窄字从落点下一列起；宽字仍从落点起（既有钉住口径）。
                if (width == 2) postTab else postTab + 1
            } else {
                column
            }

            if (config.softWrap && postTab == null && width > 0 && placedColumn > 0 &&
                placedColumn + width > config.maxColumns
            ) {
                val lineBreak = ensureLineRoom(config, visualLine)
                if (lineBreak is TabColumnState.Rejected) return lineBreak
                visualLine += 1
                column = 0
                cells.add(TabColumnCell(codePoint = codePoint, displayColumn = 0, visualLine = visualLine))
                maxColumn = maxOf(maxColumn, 0)
                column += width
                lastBaseColumn = 0
                index += charCount
                continue
            }

            cells.add(TabColumnCell(codePoint = codePoint, displayColumn = placedColumn, visualLine = visualLine))
            maxColumn = maxOf(maxColumn, placedColumn)
            column = placedColumn + width
            lastBaseColumn = placedColumn
            index += charCount
        }

        val mapping = TabColumnMapping(
            cells = cells,
            maxColumn = maxColumn,
            visualLineCount = visualLine + 1,
            logicalLineCount = logicalLine + 1,
            config = config,
        )
        return TabColumnState.Mapped(mapping = mapping, maxColumn = maxColumn, config = config)
    }

    /** 制表符落点结果：落点列、落点所在可视行；拒绝时 [rejected] 携带分支，其余为 null。 */
    private data class PlaceOutcome(
        val landing: Int,
        val visualLine: Int,
        val rejected: TabColumnState.Rejected?,
    )

    /**
     * 放制表符：按「下一个制表位」推进；软换行开启时落点超出本行容量则先断到下一可视行，
     * 再在新行上推进到第一个制表位。
     */
    private fun placeTab(
        codePoint: Int,
        config: TabColumnConfig,
        visualLine: Int,
        column: Int,
        sink: MutableList<TabColumnCell>,
    ): PlaceOutcome {
        var landing = nextStop(column, config.tabWidth)
        var currentLine = visualLine

        if (config.softWrap && landing >= config.maxColumns) {
            val lineBreak = ensureLineRoom(config, currentLine)
            if (lineBreak is TabColumnState.Rejected) {
                return PlaceOutcome(landing = column, visualLine = currentLine, rejected = lineBreak)
            }
            currentLine += 1
            landing = nextStop(0, config.tabWidth)
        }

        sink.add(TabColumnCell(codePoint = codePoint, displayColumn = landing, visualLine = currentLine))
        return PlaceOutcome(landing = landing, visualLine = currentLine, rejected = null)
    }

    /**
     * 下一制表位：从当前列出发，推进到下一个 [tabWidth] 倍数的档位列；列号 0 起算。
     */
    private fun nextStop(column: Int, tabWidth: Int): Int =
        ((column / tabWidth) + 1) * tabWidth

    /**
     * 可视行数闸：再开一条新行是否仍在 [TabColumnConfig.maxVisualLines] 内；超限返回拒绝分支。
     */
    private fun ensureLineRoom(config: TabColumnConfig, currentVisualLine: Int): TabColumnState? {
        if (currentVisualLine + 1 >= config.maxVisualLines) {
            return TabColumnState.Rejected(
                reason = TabColumnRejectReason.VISUAL_LINE_LIMIT_EXCEEDED,
                detail = "可视行数 ${currentVisualLine + 1} 超过上限 " +
                    "${config.maxVisualLines}；不裁剪尾部行，整段退回",
            )
        }
        return null
    }

    /**
     * 码点显示宽度：宽字符记 2 列，非间距组合 / 包围附加字符记 0 列，其余记 1 列。
     *
     * 宽字符区间与同包 `CodeWrapper.kt:226-238` 的 BMP 口径一致，并补入补充平面 CJK 扩展区；
     * 组合附加字符贴在前一基字上，不另占列。
     */
    private fun codePointWidth(codePoint: Int): Int {
        val type = Character.getType(codePoint)
        if (type == Character.NON_SPACING_MARK.toInt() || type == Character.ENCLOSING_MARK.toInt()) return 0
        return if (isWideCodePoint(codePoint)) 2 else 1
    }

    /** 宽字符判定：谚文、CJK 部首与表意、兼容表意、兼容标点、全角形式及补充平面 CJK 扩展区。 */
    private fun isWideCodePoint(codePoint: Int): Boolean = when (codePoint) {
        in 0x1100..0x115F,
        in 0x2E80..0xA4CF,
        in 0x3000..0x303F,
        in 0xAC00..0xD7A3,
        in 0xF900..0xFAFF,
        in 0xFE30..0xFE4F,
        in 0xFF00..0xFF60,
        in 0xFFE0..0xFFE6,
        in 0x1F300..0x1FAFF,
        in 0x20000..0x2A6DF,
        in 0x2A700..0x2B73F,
        in 0x2B740..0x2B81F,
        in 0x2B820..0x2CEAF,
        -> true

        else -> false
    }
}
