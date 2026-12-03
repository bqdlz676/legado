package io.legado.app.ui.code

/**
 * 代码搜索命中分组与跨组跳转器：纯函数、零平台依赖，先校验命中合法性，再按文件路径成组、
 * 组内行号升序，并在定序后的扁平序列上提供上一条 / 下一条不环绕导航。
 *
 * 为什么存在：编辑器查找全部结果需要一份与平台文本引擎无关的纯口径内核，先裁决「这批命中
 * 是否合法、分属哪些文件、组内怎么排、下一条 / 上一条落到哪个文件哪一行、是否顶到头尾」，
 * 再接结果列表展示与编辑器滚动定位。分组与跳转规则固定为确定性函数，同输入恒得同输出，
 * 结果顺序由显式比较器固定，不依赖 hash 遍历序。
 *
 * 排序口径：组间按文件路径升序；组内先按行号升序，同行按列号升序。导航扁平序列即组序拼接
 * 组内序，跨组时 [CodeSearchState.Jumped.crossedGroup] 记 true；首条再上一条、末条再下一条
 * 落 [CodeSearchState.Boundary]，不回卷到另一端。
 *
 * 与同包既有件分工（W22）：[CodeIndentMachine] 管单行行首空白换算列数；[CodeGutterPlanner]
 * 管折行后行号栏标记按行聚合；[MultiCursorMerger] 管字符偏移区间相交合并；本件管跨文件命中
 * 的分组、定序与跨条跳转定位，四者粒度、单位、决策对象均不同，互不引用、可独立单测。
 */
object CodeSearchGrouper {

    /**
     * 校验并分组一批命中；纯函数，不修改入参列表。
     *
     * 校验顺序固定：命中集空闸 → 条数上限闸 → 逐命中闸（路径空白 → 行号非正 → 列号非正 →
     * 片段超长）→ 分组定序。任一非法维度落封闭 sealed 分支，不抛裸异常、不补默认命中、
     * 不静默裁剪尾部或截断片段。
     *
     * @param hits 原始命中列表（顺序不限）。
     * @param limits 阈值配置，缺省取 [CodeSearchLimits.default]。
     * @return [CodeSearchState.Grouped]（带组数 / 总命中数 / 组清单）/ [CodeSearchState.Rejected]
     *   （带原因与触发命中）。
     */
    fun group(
        hits: List<SearchHit>,
        limits: CodeSearchLimits = CodeSearchLimits.default,
    ): CodeSearchState {
        if (hits.isEmpty()) {
            return CodeSearchState.Rejected(
                reason = SearchRejectReason.EMPTY_HITS,
                detail = "命中集为空：无可分组对象；须上层先召回命中再请求分组",
            )
        }
        if (hits.size > limits.maxHits) {
            return CodeSearchState.Rejected(
                reason = SearchRejectReason.HIT_LIMIT_EXCEEDED,
                detail = "命中 ${hits.size} 条超过上限 ${limits.maxHits} 条；不裁剪尾部，整段拒绝",
            )
        }

        hits.forEach { hit ->
            when {
                hit.filePath.isBlank() -> return CodeSearchState.Rejected(
                    reason = SearchRejectReason.BLANK_FILE_PATH,
                    detail = "文件路径空白：$hit；命中必须归属非空白文件路径",
                    offendingHit = hit,
                )
                hit.line <= 0 -> return CodeSearchState.Rejected(
                    reason = SearchRejectReason.NON_POSITIVE_LINE,
                    detail = "行号非正：line=${hit.line}；行号须 ≥ 1",
                    offendingHit = hit,
                )
                hit.column <= 0 -> return CodeSearchState.Rejected(
                    reason = SearchRejectReason.NON_POSITIVE_COLUMN,
                    detail = "列号非正：column=${hit.column}；列号须 ≥ 1",
                    offendingHit = hit,
                )
                hit.snippet.length > limits.maxSnippetLength -> return CodeSearchState.Rejected(
                    reason = SearchRejectReason.SNIPPET_TOO_LONG,
                    detail = "片段 ${hit.snippet.length} 字符超过上限 ${limits.maxSnippetLength}；不截断，整段拒绝",
                    offendingHit = hit,
                )
            }
        }

        val groups = hits.groupBy { it.filePath }
            .map { (filePath, groupedHits) ->
                SearchHitGroup(
                    filePath = filePath,
                    hits = groupedHits.sortedWith(hitComparator),
                )
            }
            .sortedWith(compareBy { it.filePath })

        return CodeSearchState.Grouped(
            groupCount = groups.size,
            totalHits = groups.sumOf { it.count },
            groups = groups,
        )
    }

    /**
     * 下一条：在分组定序后的扁平序列上向尾部移动一条。
     *
     * @param groups 分组快照（须由 [group] 产出，序已固定）。
     * @param current 当前所在命中；null 表示尚无落点，落到序列首条。
     * @return [CodeSearchState.Jumped]（目标命中 + 是否跨组）/ [CodeSearchState.Boundary]
     *   （末条再下一条，边为 [BoundaryEdge.LAST]，方向 [NavDirection.NEXT]，不环绕）。
     */
    fun next(groups: List<SearchHitGroup>, current: SearchHit?): CodeSearchState {
        val flat = flatten(groups)
        if (flat.isEmpty()) {
            return CodeSearchState.Boundary(
                edge = BoundaryEdge.LAST,
                direction = NavDirection.NEXT,
                current = null,
                groups = groups,
            )
        }
        val index = flat.indexOf(current)
        if (index < 0) {
            return jump(flat[0], current, groups)
        }
        if (index == flat.lastIndex) {
            return CodeSearchState.Boundary(
                edge = BoundaryEdge.LAST,
                direction = NavDirection.NEXT,
                current = current,
                groups = groups,
            )
        }
        return jump(flat[index + 1], current, groups)
    }

    /**
     * 上一条：在分组定序后的扁平序列上向头部移动一条。
     *
     * @param groups 分组快照（须由 [group] 产出，序已固定）。
     * @param current 当前所在命中；null 表示尚无落点，落到序列末条。
     * @return [CodeSearchState.Jumped]（目标命中 + 是否跨组）/ [CodeSearchState.Boundary]
     *   （首条再上一条，边为 [BoundaryEdge.FIRST]，方向 [NavDirection.PREVIOUS]，不环绕）。
     */
    fun previous(groups: List<SearchHitGroup>, current: SearchHit?): CodeSearchState {
        val flat = flatten(groups)
        if (flat.isEmpty()) {
            return CodeSearchState.Boundary(
                edge = BoundaryEdge.FIRST,
                direction = NavDirection.PREVIOUS,
                current = null,
                groups = groups,
            )
        }
        val index = flat.indexOf(current)
        if (index < 0) {
            return jump(flat.last(), current, groups)
        }
        if (index == 0) {
            return CodeSearchState.Boundary(
                edge = BoundaryEdge.FIRST,
                direction = NavDirection.PREVIOUS,
                current = current,
                groups = groups,
            )
        }
        return jump(flat[index - 1], current, groups)
    }

    /** 扁平序列：按组序拼接组内命中；导航跨组判断与首尾边界都在这条定序序列上做。 */
    private fun flatten(groups: List<SearchHitGroup>): List<SearchHit> =
        groups.flatMap { it.hits }

    /** 落到目标命中；与上一落点文件路径不同记跨组，无上一落点时不记跨组。 */
    private fun jump(
        target: SearchHit,
        current: SearchHit?,
        groups: List<SearchHitGroup>,
    ): CodeSearchState.Jumped =
        CodeSearchState.Jumped(
            target = target,
            crossedGroup = current != null && target.filePath != current.filePath,
            groups = groups,
        )

    /**
     * 命中排序比较器：先行号升序，同行按列号升序；显式比较器保证组内序与输入序、集合遍历序
     * 无关，幂等与确定序可被单测逐字核对。
     */
    private val hitComparator: Comparator<SearchHit> =
        compareBy<SearchHit> { it.line }.thenBy { it.column }
}
