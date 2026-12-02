package io.legado.app.core.index

/**
 * 目录树扁平化纯规则内核：把任意深度的卷 / 章 / 节树按展开状态压成一维行列表，供目录面板惰性列表消费。
 *
 * 为什么归 core/index：折叠态下的前序展平、层级缩进、兄弟序号、末章标记、被折叠子孙计数，都是给定
 * 树快照与已展开 id 集合后的纯拓扑规则，可在纯 JVM 下单测；本件不持有视图状态、不读时钟、不读全局
 * 状态，不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。树抓取、标题解析、树控件渲染与手势归接线层，
 * 本件只出一维行数据，不绘制任何像素。
 *
 * 〔口径冻结〕层级 0 起始（0 = 顶层）；前序遍历赋原始路径下标（0 起始）；未展开节点的整棵子树不进
 * 可见行，但被折叠子孙数记在该行上，避免用户误以为内容丢失；空标题按占位标题补位，不丢行；残缺 /
 * 非法输入一律落封闭 sealed 分支，禁 `null` 兜底、禁静默丢行、禁猜默认父级。
 */
object TocFlattener {

    /** 根级层级号：0 = 顶层。依据：与目录顺序一致的 0 起始口径，负层级即倒退非法。 */
    const val ROOT_LEVEL: Int = 0

    /** 缩进单位步长：每深一层缩进累加一个单位；接线层按自身像素 / dp 口径把单位乘成实际缩进。 */
    const val INDENT_STEP: Int = 1

    /** 树深上限：任一根到叶链路上节点数超过此值即落 [DepthOverflow]，防异常深树拖垮展平与列表。 */
    const val MAX_DEPTH: Int = 200

    /** 空标题占位前缀：置于补位序号之前，标记该节点原始标题缺失，接线层可据此置灰渲染。 */
    private const val BLANK_TITLE_PREFIX: String = "未命名·第"

    /** 空标题占位后缀：与前缀夹住序号，契合典籍目录「第 N 节」口吻。 */
    private const val BLANK_TITLE_SUFFIX: String = "节"

    /**
     * 输入树节点（不可变纯数据快照；调用方构造后传入，本件不就地改任何字段）。
     *
     * @param id 确定性节点 id：折叠 / 点击交互按 id 回传；同一份目录内必须唯一、不得为空串。
     * @param title 标题原文；trim 后为空串视为缺标题残行，展平时按占位标题补位，不丢行。
     * @param level 节点层级；0 = 顶层，越大越靠内；子层级须为父层级 +1，跳级 / 倒退属非法结构。
     * @param children 直接子节点，顺序即原目录顺序；叶子节点为空表。
     */
    data class TocNode(
        val id: String,
        val title: String,
        val level: Int,
        val children: List<TocNode>,
    )

    /**
     * 扁平行（不可变纯数据；展平函数只读输入树，不就地改任何字段）。
     *
     * @param id 对应 [TocNode.id]，折叠 / 点击交互回传用。
     * @param title 展示标题；原始标题空白时为「未命名·第 N 节」占位标题。
     * @param level 原始层级，0 = 顶层；缩进按 [indent] 算，本字段保留原始口径供回源。
     * @param indent 缩进级：层级相对根级的差值，渲染缩进 = indent × 接线层步长。
     * @param ordinal 兄弟序号：同一父节点下的 1 起始位次；根级节点共享一个虚拟父级。
     * @param canExpand 是否存在直接子节点；叶子节点不可展开。
     * @param expanded 本节点当前是否处于展开态（须同时满足可展开且 id 在已展开集合内）。
     * @param sourceOffset 原始路径下标：全树前序遍历的 0 起始位次，用于回源到原始目录条目。
     * @param foldedDescendantCount 被折叠子孙数：未展开节点整棵子树的后代总数；展开态为 0。
     * @param isLastSibling 是否为其父节点的最后一个直接子级（根级即 roots 末位），供连接线渲染。
     * @param isLastChapter 是否为可见行序列的末行（全书末章），供面板尾条样式区分。
     */
    data class TocRow(
        val id: String,
        val title: String,
        val level: Int,
        val indent: Int,
        val ordinal: Int,
        val canExpand: Boolean,
        val expanded: Boolean,
        val sourceOffset: Int,
        val foldedDescendantCount: Int,
        val isLastSibling: Boolean,
        val isLastChapter: Boolean,
    )

    /**
     * 展平封闭结果：正常成行 / 空目录 / 层级断档 / 重复节点 / id 缺失 / 深度超限 六态互斥，禁 `null`。
     */
    sealed interface TocFlatResult {

        /**
         * 展平成功：[rows] 为按前序排列的可见行序列；[totalNodeCount] 为全树节点总数（含被折叠隐藏者），
         * 供上层核对「可见行数 + 被折叠子孙数 = 总节点数」。
         */
        data class Flattened(
            val rows: List<TocRow>,
            val totalNodeCount: Int,
        ) : TocFlatResult

        /** 空目录态：roots 为空表；不猜默认树、不静默兜底，上层必须显式走空态分支。 */
        data class EmptyCatalog(val reason: String) : TocFlatResult

        /**
         * 层级断档态：子层级 > 父层级 +1（跳级），或子层级 ≤ 父层级（倒退），或根级层级非 0；
         * 规则下找不到安全归属，上层必须走提示 / 人工修正分支。[sourceOffset] 为触发非法节点的前序下标。
         */
        data class LevelGap(
            val sourceOffset: Int,
            val level: Int,
            val parentLevel: Int?,
            val reason: String,
        ) : TocFlatResult

        /** 重复节点态：同一 id 在树内出现多于一次；折叠态按 id 引用，重复会让展开 / 收起命中歧义。 */
        data class DuplicateNode(
            val id: String,
            val sourceOffset: Int,
            val reason: String,
        ) : TocFlatResult

        /** id 缺失态：节点 id 为空白串；无 id 节点无法参与展开集合与点击回传，禁止落行。 */
        data class MissingId(
            val sourceOffset: Int,
            val reason: String,
        ) : TocFlatResult

        /** 深度超限态：任一根到叶链路节点数超过 [MAX_DEPTH]；[depth] 为触发节点所在链路深度。 */
        data class DepthOverflow(
            val depth: Int,
            val sourceOffset: Int,
            val reason: String,
        ) : TocFlatResult
    }

    /** 校验期可变计数器：前序下标在递归中累加，Kotlin 递归闭包内用包装类承载可变值。 */
    private class IntRef(var value: Int)

    /**
     * 展平门面：结构校验 → 前序展平 → 折叠计数 → 末章标记。本函数纯：不读时钟、不抛运行时异常、
     * 不就地改动入参列表；同输入两次调用结果逐行一致。
     *
     * @param roots 顶层节点列表，顺序即原目录顺序；空表落 [TocFlatResult.EmptyCatalog]。
     * @param expandedIds 已展开节点 id 集合；集合内的可展开节点展示其子级，其余节点整棵子树隐藏。
     */
    fun flatten(
        roots: List<TocNode>,
        expandedIds: Set<String>,
    ): TocFlatResult {
        if (roots.isEmpty()) {
            return TocFlatResult.EmptyCatalog("目录为空：无卷 / 章 / 节节点可展平")
        }

        val validation = validate(roots)
        if (validation != null) {
            return validation
        }

        // 全树前序下标预算：原始路径下标按完整树（含被折叠隐藏者）的前序位次赋，折叠态也不漂移。
        val offsetById = mutableMapOf<String, Int>()
        var budgetedCount = 0

        fun budget(node: TocNode) {
            offsetById[node.id] = budgetedCount
            budgetedCount += 1
            node.children.forEach { budget(it) }
        }
        roots.forEach { budget(it) }

        val rows = mutableListOf<TocRow>()
        var unnamedCounter = 0

        /** 后代总数：折叠行上记被隐藏子孙数；递归为纯计数，不改动节点。 */
        fun descendantCount(node: TocNode): Int =
            node.children.sumOf { 1 + descendantCount(it) }

        fun walk(
            node: TocNode,
            siblingCount: Int,
            siblingIndex: Int,
        ) {
            val sourceOffset = offsetById.getValue(node.id)
            val hasChildren = node.children.isNotEmpty()
            val expanded = hasChildren && node.id in expandedIds
            val folded = if (expanded) 0 else descendantCount(node)
            val title = if (node.title.isBlank()) {
                unnamedCounter += 1
                "$BLANK_TITLE_PREFIX$unnamedCounter$BLANK_TITLE_SUFFIX"
            } else {
                node.title.trim()
            }
            rows.add(
                TocRow(
                    id = node.id,
                    title = title,
                    level = node.level,
                    indent = (node.level - ROOT_LEVEL) * INDENT_STEP,
                    ordinal = siblingIndex + 1,
                    canExpand = hasChildren,
                    expanded = expanded,
                    sourceOffset = sourceOffset,
                    foldedDescendantCount = folded,
                    isLastSibling = siblingIndex == siblingCount - 1,
                    isLastChapter = false,
                ),
            )
            if (expanded) {
                node.children.forEachIndexed { index, child ->
                    walk(child, node.children.size, index)
                }
            }
        }

        roots.forEachIndexed { index, root -> walk(root, roots.size, index) }

        // 末章标记：可见行序列末条置真；其余行保持 false。
        val lastIndex = rows.lastIndex
        val marked = rows.mapIndexed { index, row ->
            if (index == lastIndex) row.copy(isLastChapter = true) else row
        }
        return TocFlatResult.Flattened(rows = marked, totalNodeCount = budgetedCount)
    }

    /**
     * 结构校验：空表由门面拦截；本递归依次查 id 缺失 → 重复 id → 层级断档 → 深度超限，命中首个非法即返回
     * 对应 sealed 分支。校验顺序固定，保证同一份非法树两次调用落同一分支、同一节点下标（确定性）。
     */
    private fun validate(roots: List<TocNode>): TocFlatResult? {
        val seenIds = mutableSetOf<String>()
        val offset = IntRef(0)

        fun walk(
            node: TocNode,
            parentLevel: Int?,
            depth: Int,
        ): TocFlatResult? {
            val myOffset = offset.value

            if (node.id.isBlank()) {
                return TocFlatResult.MissingId(
                    sourceOffset = myOffset,
                    reason = "第 $myOffset 个节点 id 为空串，无法作为折叠 / 点击回传键",
                )
            }
            if (!seenIds.add(node.id)) {
                return TocFlatResult.DuplicateNode(
                    id = node.id,
                    sourceOffset = myOffset,
                    reason = "节点 id「${node.id}」在目录内重复，折叠态按 id 引用会命中歧义",
                )
            }

            if (parentLevel == null) {
                if (node.level != ROOT_LEVEL) {
                    return TocFlatResult.LevelGap(
                        sourceOffset = myOffset,
                        level = node.level,
                        parentLevel = null,
                        reason = "根级节点层级为 ${node.level}，根级须为 $ROOT_LEVEL",
                    )
                }
            } else {
                if (node.level > parentLevel + 1) {
                    return TocFlatResult.LevelGap(
                        sourceOffset = myOffset,
                        level = node.level,
                        parentLevel = parentLevel,
                        reason = "层级断档：子层级 ${node.level} 较父层级 $parentLevel 跳级，缺中间层归属",
                    )
                }
                if (node.level <= parentLevel) {
                    return TocFlatResult.LevelGap(
                        sourceOffset = myOffset,
                        level = node.level,
                        parentLevel = parentLevel,
                        reason = "层级倒退：子层级 ${node.level} 不浅于父层级 $parentLevel，树结构非法",
                    )
                }
            }

            if (depth > MAX_DEPTH) {
                return TocFlatResult.DepthOverflow(
                    depth = depth,
                    sourceOffset = myOffset,
                    reason = "树深 $depth 超过上限 $MAX_DEPTH，拒绝展平以防列表与递归失控",
                )
            }

            offset.value += 1
            node.children.forEach { child ->
                val error = walk(child, node.level, depth + 1)
                if (error != null) return error
            }
            return null
        }

        roots.forEach { root ->
            val error = walk(root, parentLevel = null, depth = 1)
            if (error != null) return error
        }
        return null
    }
}
