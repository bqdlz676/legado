package io.legado.app.ui.code

/**
 * 注释密度统计器：纯函数、零平台依赖，逐行分类累计代码 / 注释 / 空白三类行数，按
 * 「注释行 × 1000 ÷ 非空白行」算千分比密度，低于阈值进偏低态，四类边界落 sealed 拒绝。
 *
 * 为什么存在：编辑器壳需要一个不依赖 `TextView` / 词法引擎的纯口径内核，先裁决「这批
 * 源码注释够不够、落在哪一档」，再接提示条；分类与计数规则固定为确定性函数，同输入恒得
 * 同输出，三类合计不依赖集合遍历的 hash 遍历序。
 *
 * 与同包既有件分工（W22 域区别）：`CodeIndentMachine` 管单行行首空白换算列数；
 * `CodeGutterPlanner` 管行号栏槽位归属与标记聚合；`CodeSearchGrouper` 管搜索命中分组
 * 排序；本件只管行级三类计数与密度档位，互不引用、可独立单测。
 */
object CommentDensityCounter {

    /**
     * 初始状态：尚未分析，不携带统计结果。
     *
     * @return [CommentDensityState.Idle]。
     */
    fun initial(): CommentDensityState = CommentDensityState.Idle

    /**
     * 按事件迁移到下一状态；纯函数，不修改入参状态。
     *
     * @param state 当前状态（不被修改）。
     * @param event 触发事件。
     * @return 下一状态：[CommentDensityEvent.Reset] 恒回 [CommentDensityState.Idle]；
     * [CommentDensityEvent.ApplyConfig] 落 [CommentDensityState.ConfigApplied]；
     * [CommentDensityEvent.AnalyzeLines] 用当前配置（无配置态取默认配置）跑 [evaluate]。
     */
    fun reduce(
        state: CommentDensityState,
        event: CommentDensityEvent,
    ): CommentDensityState = when (event) {
        is CommentDensityEvent.Reset -> initial()
        is CommentDensityEvent.ApplyConfig -> CommentDensityState.ConfigApplied(event.config)
        is CommentDensityEvent.AnalyzeLines -> {
            val config = (state as? CommentDensityState.ConfigApplied)?.config
                ?: CommentDensityConfig.default
            evaluate(event.lines, config)
        }
    }

    /**
     * 统计一批行：逐行分类累计，密度 = 注释行 × 1000 ÷ 非空白行（四舍五入到千分比整数）。
     *
     * 校验顺序：行集空闸 → 行数超上限闸 → 逐行未知字符闸 → 非空白为 0 闸 → 密度档位判定。
     * 任一非法维度落封闭 sealed 分支，不抛裸异常、不补默认密度、不在代码与注释间静默取其一。
     *
     * @param lines 待统计行序列；行序不影响三类合计，仅影响逐行细节记录。
     * @param config 阈值与上限配置，缺省取 [CommentDensityConfig.default]。
     * @return 达标 / 偏低 / 拒绝三态之一；密度 ≥ 阈值落达标，低于阈值落偏低（携带阈值）。
     */
    fun evaluate(
        lines: List<String>,
        config: CommentDensityConfig = CommentDensityConfig.default,
    ): CommentDensityState {
        if (lines.isEmpty()) {
            return CommentDensityState.Rejected(
                reason = DensityRejectReason.EMPTY_SET,
                detail = "行集为空：0 行，无可统计对象",
            )
        }
        if (lines.size > config.maxLines) {
            return CommentDensityState.Rejected(
                reason = DensityRejectReason.OVER_LIMIT,
                detail = "行数 ${lines.size} 超过上限 ${config.maxLines} 行",
            )
        }

        var codeLines = 0
        var commentLines = 0
        var blankLines = 0
        var blockOpen = false

        lines.forEachIndexed { index, line ->
            firstUnknownControl(line)?.let { bad ->
                val stats = CommentDensityStats(codeLines, commentLines, blankLines)
                return CommentDensityState.Rejected(
                    reason = DensityRejectReason.UNKNOWN_LINE_TYPE,
                    detail = "第 ${index + 1} 行出现不可信控制字符 " +
                        "U+${bad.code.toString(16).uppercase().padStart(4, '0')}，无法判为代码 / 注释 / 空白",
                    stats = stats,
                )
            }

            when (classifyLine(line, blockOpen)) {
                CommentLineCategory.CODE -> codeLines += 1
                CommentLineCategory.COMMENT -> commentLines += 1
                CommentLineCategory.BLANK -> blankLines += 1
            }
            blockOpen = refreshBlockOpen(line, blockOpen)
        }

        val stats = CommentDensityStats(codeLines, commentLines, blankLines)
        if (stats.nonBlankLines == 0) {
            return CommentDensityState.Rejected(
                reason = DensityRejectReason.ZERO_NON_BLANK,
                detail = "非空白行 0：整批全空白行，密度分母为 0，禁止除零兜底",
                stats = stats,
            )
        }

        val density = densityPerMille(commentLines, stats.nonBlankLines)
        return if (density >= config.thresholdPerMille) {
            CommentDensityState.MeetsThreshold(
                densityPerMille = density,
                totalLines = stats.totalLines,
                stats = stats,
            )
        } else {
            CommentDensityState.LowComment(
                densityPerMille = density,
                thresholdPerMille = config.thresholdPerMille,
                stats = stats,
            )
        }
    }

    /**
     * 单行分类：整行空白落 [CommentLineCategory.BLANK]；块注释未闭合期间及其续行、
     * 行注释前缀、块注释开场前缀落 [CommentLineCategory.COMMENT]；其余落 [CommentLineCategory.CODE]。
     *
     * @param line 待分类整行原文。
     * @param blockOpen 上一行结束时块注释是否仍未闭合。
     * @return 三类之一；未知字符已在 [evaluate] 前置闸拦截，不在此返回 null。
     */
    private fun classifyLine(line: String, blockOpen: Boolean): CommentLineCategory {
        if (line.all { it == ' ' || it == '\t' || it == '\r' }) {
            return CommentLineCategory.BLANK
        }
        val trimmed = line.trimStart()
        if (blockOpen) {
            return CommentLineCategory.COMMENT
        }
        if (trimmed.startsWith("//") ||
            trimmed.startsWith("/*") ||
            trimmed.startsWith("*")
        ) {
            return CommentLineCategory.COMMENT
        }
        return CommentLineCategory.CODE
    }

    /**
     * 扫描一行更新块注释开合状态：跳过双引号字符串内部，字符串内的 `/*` 不计块注释开场。
     *
     * @param line 待扫描整行原文。
     * @param open 进入本行前块注释是否未闭合。
     * @return 离开本行后块注释是否仍未闭合。
     */
    private fun refreshBlockOpen(line: String, open: Boolean): Boolean {
        var inString = false
        var blockOpen = open
        var index = 0
        while (index < line.length) {
            val c = line[index]
            when {
                inString -> {
                    when {
                        c == '\\' -> index += 2
                        c == '"' -> {
                            inString = false
                            index += 1
                        }
                        else -> index += 1
                    }
                }
                c == '"' -> {
                    inString = true
                    index += 1
                }
                !blockOpen && c == '/' && peek(line, index + 1) == '*' -> {
                    blockOpen = true
                    index += 2
                }
                blockOpen && c == '*' && peek(line, index + 1) == '/' -> {
                    blockOpen = false
                    index += 2
                }
                else -> index += 1
            }
        }
        return blockOpen
    }

    /** 取偏移字符；越界返回空字符，供前缀配对判定。 */
    private fun peek(line: String, offset: Int): Char =
        if (offset in line.indices) line[offset] else '\u0000'

    /** 查找首个不可信控制字符：NUL 或除 Tab / 回车外的 C0 控制符；无可信问题返回 null。 */
    private fun firstUnknownControl(line: String): Char? = line.firstOrNull {
        it == '\u0000' || (it.code in 1..31 && it != '\t' && it != '\r')
    }

    /**
     * 千分比密度四舍五入：`注释行 × 1000 ÷ 非空白行`，半值向上取整；长整型中间值防溢出。
     *
     * @param commentLines 注释行数（分子）。
     * @param nonBlankLines 非空白行数（分母，调用方已保证 > 0）。
     * @return 四舍五入后的千分比整数。
     */
    private fun densityPerMille(commentLines: Int, nonBlankLines: Int): Int {
        val numerator = commentLines * 1000L
        val rounded = (numerator * 2 + nonBlankLines) / (2L * nonBlankLines)
        return rounded.toInt()
    }
}
