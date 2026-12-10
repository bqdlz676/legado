package io.legado.app.ui.code

/**
 * 折叠区间分组器：纯函数、零平台依赖，按行级缩进层级把相邻同深度行合并成可折叠区间，
 * 并在编辑后按区间键校验上一轮折叠态、剔除失效区间。
 *
 * 为什么存在：编辑器壳需要一个不依赖 `sora` / `TextView` 文本引擎的纯口径内核，先算出
 * 「这批行能折成哪几段、哪几段折叠态在编辑后仍然有效」，再接折叠箭头绘制与正文隐藏；
 * 分组规则固定为确定性函数，同输入恒得同输出，结果顺序由显式比较器固定，不依赖任何
 * hash 遍历序。
 *
 * 分组口径：行集先按行号归一升序；一段连续行内缩进层级相同的相邻行并入同一区间，
 * 区间深度取该层级；层级一变即另起一段；跨度（闭区间行数）不足 [CodeFoldLimits.minFoldableLines]
 * 的行组丢弃；输出按起始行升序、同起点按止点、再按深度升序稳定排列。
 *
 * 与同包既有件分工（W22）：[CodeGutterPlanner] 管折行后行号栏标记按行聚合，粒度是逻辑
 * 行号 + 标记类型；[CodeIndentMachine] 管单行行首空白换算列数与缩进层级；[MultiCursorMerger]
 * 管字符偏移区间相交 / 相接合并；本件管行级缩进层级的区间分组与折叠态失效剔除，四者粒度、
 * 单位、决策对象均不同，互不引用、可独立单测。
 */
object CodeFolder {

    /**
     * 计算区间表：校验行集合法性后分组、过滤短跨度行组，产出已计算区间表（折叠态为空集）。
     *
     * 校验顺序固定：空行集闸 → 缩进为负闸 → 行数上限闸 → 分组 → 区间倒置防御闸 →
     * 最小跨度过滤 → 区间数上限闸。任一非法维度落封闭 sealed 分支，不抛裸异常、不补默认
     * 区间、不静默裁剪尾部区间。
     *
     * @param lines 待分组行序列（行号可乱序，分组前按行号归一）。
     * @param limits 阈值配置，缺省取 [CodeFoldLimits.default]。
     * @return [CodeFoldState.Computed]（携带区间表，折叠态为空集）/ [CodeFoldState.Rejected]
     *   （带原因与触发行 / 触发区间）。
     */
    fun computeRegions(
        lines: List<CodeFoldLine>,
        limits: CodeFoldLimits = CodeFoldLimits.default,
    ): CodeFoldState {
        if (lines.isEmpty()) {
            return CodeFoldState.Rejected(
                reason = CodeFoldRejectReason.EMPTY_LINES,
                detail = "行集为空：没有任何一行可参与区间计算，空表不产出区间",
            )
        }

        lines.firstOrNull { it.indentDepth < 0 }?.let { bad ->
            return CodeFoldState.Rejected(
                reason = CodeFoldRejectReason.NEGATIVE_INDENT,
                detail = "第 ${bad.lineIndex} 行缩进层级为负：${bad.indentDepth}；层级方向无定义，" +
                    "拒绝而非钳成 0",
                offendingLine = bad.lineIndex,
            )
        }

        if (lines.size > limits.maxLines) {
            return CodeFoldState.Rejected(
                reason = CodeFoldRejectReason.LINE_COUNT_LIMIT_EXCEEDED,
                detail = "行数 ${lines.size} 超过上限 ${limits.maxLines} 行；整批拒绝，不逐行继续分组",
            )
        }

        val ordered = lines.sortedBy { it.lineIndex }
        val runs = collectRuns(ordered)

        runs.firstOrNull { it.endLine < it.startLine }?.let { reversed ->
            return CodeFoldState.Rejected(
                reason = CodeFoldRejectReason.REVERSED,
                detail = "区间倒置：[${reversed.startLine}, ${reversed.endLine}]，止点早于起点；" +
                    "禁止把倒序区间静默交换",
                offendingRegion = reversed,
            )
        }

        val kept = runs.filter { region ->
            region.endLine - region.startLine + 1 >= limits.minFoldableLines
        }

        if (kept.size > limits.maxRegions) {
            return CodeFoldState.Rejected(
                reason = CodeFoldRejectReason.REGION_COUNT_LIMIT_EXCEEDED,
                detail = "区间数 ${kept.size} 超过上限 ${limits.maxRegions} 个；整批拒绝，" +
                    "不裁剪尾部区间",
            )
        }

        val regions = kept.sortedWith(
            compareBy({ it.startLine }, { it.endLine }, { it.depth }),
        )
        return CodeFoldState.Computed(
            regions = regions,
            folded = emptySet(),
            foldedCount = 0,
        )
    }

    /**
     * 恢复折叠态：先用当前行集重算区间表，再把上一轮已折叠区间按键（起点 / 止点 / 深度
     * 全等）与当前表比对；仍命中当前表的区间保留，行数变化后失效（起点 / 止点 / 深度任一
     * 对不上）的区间剔除，不按行号平移猜测。
     *
     * 校验顺序固定：当前行集走 [computeRegions] 全部闸 → 上一轮折叠区间倒置闸 → 按键比对
     * 保留有效项。比对结果幂等：同一当前表重复恢复两次，保留集合与条数一致。
     *
     * @param lines 当前行集（编辑后的最新版本）。
     * @param previousFolded 上一轮已折叠区间集合；按键与当前区间表比对。
     * @param limits 阈值配置，缺省取 [CodeFoldLimits.default]。
     * @return [CodeFoldState.Computed]（当前区间表 + 有效折叠集合 + 折叠条数）/
     *   [CodeFoldState.Rejected]（当前行集非法或上一轮区间倒置，带原因）。
     */
    fun restore(
        lines: List<CodeFoldLine>,
        previousFolded: Set<CodeFoldRegion>,
        limits: CodeFoldLimits = CodeFoldLimits.default,
    ): CodeFoldState {
        val computed = computeRegions(lines, limits)
        if (computed is CodeFoldState.Rejected) return computed

        previousFolded.firstOrNull { it.endLine < it.startLine }?.let { reversed ->
            return CodeFoldState.Rejected(
                reason = CodeFoldRejectReason.REVERSED,
                detail = "上一轮折叠区间倒置：[${reversed.startLine}, ${reversed.endLine}]，" +
                    "止点早于起点；禁止把倒序区间静默交换",
                offendingRegion = reversed,
            )
        }

        val current = (computed as CodeFoldState.Computed).regions
        val currentSet = current.toSet()
        val folded = previousFolded.filter { it in currentSet }.toSet()
        return CodeFoldState.Computed(
            regions = current,
            folded = folded,
            foldedCount = folded.size,
        )
    }

    /**
     * 把已按行号升序的行序列切成同深度连续行组；相邻同深度行并入一组，层级一变另起一组。
     *
     * @param ordered 按行号升序排列的行序列（非空，空集闸已在入口通过）。
     * @return 未过滤跨度的原始区间列表，顺序即行号顺序。
     */
    private fun collectRuns(ordered: List<CodeFoldLine>): List<CodeFoldRegion> {
        val runs = mutableListOf<CodeFoldRegion>()
        var startLine = ordered[0].lineIndex
        var depth = ordered[0].indentDepth
        var lastLine = ordered[0].lineIndex

        for (index in 1 until ordered.size) {
            val current = ordered[index]
            if (current.indentDepth != depth) {
                runs.add(CodeFoldRegion(startLine = startLine, endLine = lastLine, depth = depth))
                startLine = current.lineIndex
                depth = current.indentDepth
            }
            lastLine = current.lineIndex
        }
        runs.add(CodeFoldRegion(startLine = startLine, endLine = lastLine, depth = depth))
        return runs
    }
}
