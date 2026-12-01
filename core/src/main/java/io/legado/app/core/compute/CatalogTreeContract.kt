package io.legado.app.core.compute

/**
 * 典籍目录树层级归一与折叠决策契约（纯规则内核，零平台依赖）。
 *
 * 为什么归 core：扁平行归树、跳级补虚、同级重名加序号、折叠可见行、查询过滤保留祖先链、
 * 超长目录分页窗口，都是给定扁平行表后的纯拓扑规则，可在纯 JVM 下单测；本件不持有视图
 * 状态、不读时钟、不读全局状态，不 import `android.*` 与 `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。目录抓取、标题解析、树控件渲染与手势
 * 归接线层，本件只出树快照、可见行序列与分页窗口决策数据。
 *
 * 〔口径冻结〕层级 0 起始（0 = 顶层），输入允许从 2 起（根链补虚），负数属非法倒退；同层
 * 重名首条留原名、其后加 `·二` / `·三` 序号后缀，改动进 [RepairRecord] 回源；可见行前序
 * 展平，折叠节点自身可见、子孙整段隐藏；过滤保留命中节点全部祖先链，无命中返空可见序列；
 * 残缺 / 非法输入一律落封闭 sealed 分支，禁 `null` 兜底、禁静默丢行、禁猜默认父级。
 */
object CatalogTreeContract {

    /** 默认分页容量（可见行 / 页）。依据：一屏目录条目量级；超出由窗口切片，不在内核全量渲染。 */
    const val DEFAULT_PAGE_SIZE: Int = 50

    /** 根级层级号：0 = 顶层。依据：与目录顺序一致的 0 起始口径，负层级即倒退非法。 */
    const val ROOT_LEVEL: Int = 0

    /** 重名序号分隔符：置于原名与序号之间，避免与标题自带间隔混淆。 */
    private const val SEQ_SEPARATOR: String = "·"

    /** 补虚节点标题前缀：标记该节点为骨架补位，接线层可据此置灰 / 虚线渲染。 */
    private const val VIRTUAL_TITLE_PREFIX: String = "（补）"

    /** 序号中文基数表：同级重名第 2~10 条用中文序号，契合典籍目录口吻；超出回退阿拉伯数字。 */
    private val CN_NUMERALS: List<String> =
        listOf("二", "三", "四", "五", "六", "七", "八", "九", "十")

    /**
     * 目录扁平行（不可变纯数据；构建函数只读它，不就地改任何字段）。
     *
     * @param title 条目标题原文；trim 后为空串视为缺标题残行。
     * @param level 目录层级；0 = 顶层，越大越靠内；负数属非法倒退。
     * @param sourceOffset 在原始扁平行表中的下标（0 起始）；补虚节点无对应行，下标为空。
     */
    data class CatalogRow(
        val title: String,
        val level: Int,
        val sourceOffset: Int,
    )

    /**
     * 树节点（不可变纯数据快照；内部构建期用可变子表，冻结后产出本类型）。
     *
     * @param id 确定性节点 id：真实节点 `r<sourceOffset>`，补虚节点 `v<层级>-<序号>`；折叠态按
     *   id 引用，两次同输入构建 id 一致（确定性）。
     * @param title 归一后标题；补虚节点为占位标题，重名条目已加序号后缀。
     * @param level 节点层级，与 [ROOT_LEVEL] 起算口径一致。
     * @param children 直接子节点，顺序即原扁平行顺序。
     * @param isVirtual 是否为跳级 / 根链补位生成的骨架节点。
     * @param sourceOffset 来源行下标；补虚节点为 null。
     */
    data class TreeNode(
        val id: String,
        val title: String,
        val level: Int,
        val children: List<TreeNode>,
        val isVirtual: Boolean,
        val sourceOffset: Int?,
    )

    /** 修补类型：跳级 / 根链补虚节点，或同级重名改名记录。 */
    enum class RepairKind {
        /** 层级跳级（0 → 2）或首行根链（2 起）补出的中间骨架节点。 */
        FilledGap,

        /** 同级重名条目追加了序号后缀。 */
        Renamed,
    }

    /**
     * 修补记录：归一过程中对原始扁平行做过的每一处改动，供回源核对与上层展示「已自愈」标记。
     *
     * @param kind 修补类型（补虚 / 改名）。
     * @param offset 来源行下标；补虚节点无对应行时为挂载参考行下标。
     * @param level 修补发生的层级。
     * @param originalTitle 原始标题（改名前 / 补虚占位前）。
     * @param resolvedTitle 归一后标题。
     * @param reason 修补依据（中文短句，含跳级差或重名位置说明）。
     */
    data class RepairRecord(
        val kind: RepairKind,
        val offset: Int?,
        val level: Int,
        val originalTitle: String,
        val resolvedTitle: String,
        val reason: String,
    )

    /** 折叠 / 展开口径：决定哪些子孙随父级隐藏。 */
    sealed interface ExpandMode {

        /** 全部展开：所有层级节点均可见。 */
        data object AllExpanded : ExpandMode

        /** 全部收起：仅根级节点可见，其子孙整段隐藏。 */
        data object AllCollapsed : ExpandMode

        /** 仅展开一层：根级与其直接子级可见，孙级及以下隐藏。 */
        data object ExpandedFirstLevel : ExpandMode

        /** 按指定节点 id 集合收起；集合内节点的子孙隐藏，其余按全展开处理。 */
        data class ByIds(val collapsedIds: Set<String>) : ExpandMode
    }

    /**
     * 可见行视图快照：展平后的一行目录，供接线层直接挂树控件渲染。
     *
     * @param nodeId 对应 [TreeNode.id]，折叠 / 点击交互回传用。
     * @param title 展示标题（已加序号）。
     * @param level 缩进层级，渲染缩进按它算。
     * @param sourceOffset 来源行下标；补虚节点为 null。
     * @param hasChildren 是否存在直接子节点。
     * @param collapsed 本节点当前是否处于收起态（其子级被隐藏）。
     * @param isVirtual 是否为补虚骨架节点。
     */
    data class TreeRowView(
        val nodeId: String,
        val title: String,
        val level: Int,
        val sourceOffset: Int?,
        val hasChildren: Boolean,
        val collapsed: Boolean,
        val isVirtual: Boolean,
    )

    /**
     * 分页窗口切片：可见行总数、当前页起止下标；越界页码按夹取口径处理，不抛异常。
     *
     * @param page 页码（0 起始）。
     * @param pageSize 每页容量；调用方传入非法值在入口闸拒绝。
     * @param totalVisible 折叠 + 过滤后的可见行总数（切片前）。
     * @param startIndex 当前页首行在全量可见序列中的下标（含）。
     * @param endIndex 当前页末行下标（不含）。
     */
    data class PagingWindow(
        val page: Int,
        val pageSize: Int,
        val totalVisible: Int,
        val startIndex: Int,
        val endIndex: Int,
    )

    /** 归一后的目录树快照；roots 为顶层节点列表，顺序即原目录顺序。 */
    data class CatalogTree(val roots: List<TreeNode>)

    /**
     * 归一封闭结果：正常建成 / 自愈修补 / 不可解 / 数据不足 四态互斥，禁 `null`。
     */
    sealed interface CatalogTreeResult {

        /**
         * 一次建成：无补虚、无改名；[visible] 为折叠 + 过滤 + 分页后的可见行切片；过滤无命中时
         * 为空表（显式空态，不降级全量）；[hitCount] 为查询命中节点数，0 表示过滤无命中。
         */
        data class Built(
            val tree: CatalogTree,
            val visible: List<TreeRowView>,
            val window: PagingWindow,
            val hitCount: Int,
        ) : CatalogTreeResult

        /**
         * 自愈建成：过程补过虚节点或改过重名；[repairs] 逐条留痕，[visible] 口径同 [Built]。
         */
        data class Repaired(
            val tree: CatalogTree,
            val repairs: List<RepairRecord>,
            val visible: List<TreeRowView>,
            val window: PagingWindow,
            val hitCount: Int,
        ) : CatalogTreeResult

        /**
         * 不可解：层级倒退 / 悬空父级等非法结构，规则下找不到安全归属；上层必须走提示 / 人工
         * 修正分支，不得把本态解释为「已建成」。[offset] 为触发非法的扁平行下标（0 起始）。
         */
        data class Unresolvable(val offset: Int, val reason: String) : CatalogTreeResult

        /**
         * 数据不足：空目录、缺标题、分页参数非法等输入残缺；不猜默认树、不静默兜底。
         */
        data class InsufficientData(val reason: String) : CatalogTreeResult
    }

    /** 内部可变构建节点：构建期挂子表，冻结时转 [TreeNode]。 */
    private class BuilderNode(

        val id: String,
        var title: String,
        val level: Int,
        val isVirtual: Boolean,
        val sourceOffset: Int?,
        val children: MutableList<BuilderNode> = mutableListOf(),
    )

    /**
     * 目录归一门面：校验 → 建栈归树 → 同级重名加序 → 过滤标记 → 折叠展平 → 分页切片。
     * 本函数纯：不读时钟、不抛运行时异常、不就地改动入参列表；同输入两次调用结果一致。
     *
     * @param rows 目录扁平行表；空表落 [CatalogTreeResult.InsufficientData]。
     * @param mode 折叠 / 展开口径；默认全展开。
     * @param query 查询词；空白串视为不过滤。
     * @param page 页码（0 起始）；负数落 [CatalogTreeResult.InsufficientData]。
     * @param pageSize 每页可见行数；非正数落 [CatalogTreeResult.InsufficientData]。
     */
    fun build(
        rows: List<CatalogRow>,
        mode: ExpandMode = ExpandMode.AllExpanded,
        query: String? = null,
        page: Int = 0,
        pageSize: Int = DEFAULT_PAGE_SIZE,
    ): CatalogTreeResult {
        if (rows.isEmpty()) {
            return CatalogTreeResult.InsufficientData("目录为空，无条目可归一成树")
        }
        if (pageSize <= 0) {
            return CatalogTreeResult.InsufficientData("分页窗口容量非法：$pageSize，须为正整数")
        }
        if (page < ROOT_LEVEL) {
            return CatalogTreeResult.InsufficientData("分页页码非法：$page，须 ≥ 0")
        }
        val blankOffset = rows.indexOfFirst { it.title.isBlank() }
        if (blankOffset >= 0) {
            return CatalogTreeResult.Unresolvable(
                offset = blankOffset,
                reason = "第 $blankOffset 行标题空白，目录条目缺标题字段，无法归树",
            )
        }

        val repairs = mutableListOf<RepairRecord>()
        val roots = mutableListOf<BuilderNode>()
        val stack = mutableListOf<BuilderNode>()
        var virtualCounter = 0

        rows.forEachIndexed { index, row ->
            if (row.level < ROOT_LEVEL) {
                return CatalogTreeResult.Unresolvable(
                    offset = index,
                    reason = "第 $index 行层级为负（${row.level}），层级倒退非法且无法修复",
                )
            }

            // 回溯闭合：弹出层级不浅于当前行的节点，回到父级路径。
            while (stack.isNotEmpty() && stack.last().level >= row.level) {
                stack.removeAt(stack.lastIndex)
            }

            // 悬空倒退：根级已闭合，当前行仍挂在更深层级的父级下，父级不存在且不可猜。
            if (stack.isEmpty() && row.level > ROOT_LEVEL && index > 0) {
                return CatalogTreeResult.Unresolvable(
                    offset = index,
                    reason = "第 $index 行层级 ${row.level} 属悬空倒退：根级已闭合，无层级 ${row.level - 1} 的现存父级，无法修复",
                )
            }

            // 跳级补虚：当前父级与行层级之间缺层，逐层补骨架节点（含首行从 2 起的根链）。
            while ((stack.lastOrNull()?.level ?: (ROOT_LEVEL - 1)) < row.level - 1) {
                virtualCounter += 1
                val virtualLevel = (stack.lastOrNull()?.level ?: (ROOT_LEVEL - 1)) + 1
                val virtual = BuilderNode(
                    id = "v$virtualCounter-$virtualLevel",
                    title = "$VIRTUAL_TITLE_PREFIX 层级 $virtualLevel",
                    level = virtualLevel,
                    isVirtual = true,
                    sourceOffset = null,
                )
                if (stack.isEmpty()) {
                    roots.add(virtual)
                } else {
                    stack.last().children.add(virtual)
                }
                repairs.add(
                    RepairRecord(
                        kind = RepairKind.FilledGap,
                        offset = row.sourceOffset,
                        level = virtualLevel,
                        originalTitle = "",
                        resolvedTitle = virtual.title,
                        reason = "第 $index 行层级 ${row.level} 跳级，补出层级 $virtualLevel 骨架节点",
                    ),
                )
                stack.add(virtual)
            }

            val node = BuilderNode(
                id = "r${row.sourceOffset}",
                title = row.title.trim(),
                level = row.level,
                isVirtual = false,
                sourceOffset = row.sourceOffset,
            )
            if (stack.isEmpty()) {
                roots.add(node)
            } else {
                stack.last().children.add(node)
            }
            stack.add(node)
        }

        renameSiblings(roots, repairs)
        val frozenRoots = freeze(roots)
        val tree = CatalogTree(frozenRoots)
        val (visibleAll, hitCount) = flatten(frozenRoots, mode, query)
        val window = sliceWindow(visibleAll, page, pageSize)
        val visible = visibleAll.slice(window.startIndex until window.endIndex)

        return if (repairs.isEmpty()) {
            CatalogTreeResult.Built(tree, visible, window, hitCount)
        } else {
            CatalogTreeResult.Repaired(tree, repairs, visible, window, hitCount)
        }
    }

    /**
     * 同级重名加序：同一父节点下标题相同的直接子级，首条保留原名，其后依次追加序号后缀；
     * 改名逐条记入 [repairs]。递归处理全部层级；不同父节点下的同名互不影响。
     */
    private fun renameSiblings(
        nodes: List<BuilderNode>,
        repairs: MutableList<RepairRecord>,
    ) {
        nodes.groupBy { it.title }.forEach { (_, siblings) ->
            if (siblings.size <= 1) return@forEach
            siblings.forEachIndexed { slot, node ->
                if (slot == 0) return@forEachIndexed
                val original = node.title
                node.title = original + SEQ_SEPARATOR + sequenceLabel(slot + 1)
                repairs.add(
                    RepairRecord(
                        kind = RepairKind.Renamed,
                        offset = node.sourceOffset,
                        level = node.level,
                        originalTitle = original,
                        resolvedTitle = node.title,
                        reason = "同级重名（第 ${slot + 1} 条），追加序号后缀消歧",
                    ),
                )
            }
        }
        nodes.forEach { renameSiblings(it.children, repairs) }
    }

    /** 序号标签：第 2~10 条用中文基数，超出回退阿拉伯数字；序号口径集中此处。 */
    private fun sequenceLabel(ordinal: Int): String {
        val idx = ordinal - 2
        return if (idx in CN_NUMERALS.indices) CN_NUMERALS[idx] else ordinal.toString()
    }

    /** 构建期可变子表递归冻结为不可变 [TreeNode] 快照；顺序保持原目录序。 */
    private fun freeze(nodes: List<BuilderNode>): List<TreeNode> = nodes.map { node ->
        TreeNode(
            id = node.id,
            title = node.title,
            level = node.level,
            children = freeze(node.children),
            isVirtual = node.isVirtual,
            sourceOffset = node.sourceOffset,
        )
    }

    /**
     * 过滤标记 + 折叠展平两遍纯函数：先标命中节点与其祖先，再按折叠口径前序展平。
     *
     * @return 可见行序列（切片前全量）与命中节点数。
     */
    private fun flatten(
        roots: List<TreeNode>,
        mode: ExpandMode,
        query: String?,
    ): Pair<List<TreeRowView>, Int> {
        val hasQuery = !query.isNullOrBlank()
        val q = query?.trim().orEmpty()

        val hitIds = mutableSetOf<String>()
        val ancestorIds = mutableSetOf<String>()

        fun mark(node: TreeNode): Boolean {
            val selfHit = hasQuery && node.title.contains(q, ignoreCase = true)
            val childHit = node.children.any { mark(it) }
            if (selfHit) hitIds.add(node.id)
            if (selfHit || childHit) ancestorIds.add(node.id)
            return selfHit || childHit
        }
        roots.forEach { mark(it) }

        val rows = mutableListOf<TreeRowView>()

        fun walk(node: TreeNode, depth: Int, ancestorOpen: Boolean) {
            val kept = !hasQuery || node.id in ancestorIds
            if (!kept || !ancestorOpen) return

            // 过滤态强制展开命中链；非过滤态按折叠口径判定本节点是否收起子孙。
            val hidesChildren = when {
                hasQuery -> false
                mode is ExpandMode.AllCollapsed -> true
                mode is ExpandMode.ExpandedFirstLevel -> depth >= ROOT_LEVEL + 1
                mode is ExpandMode.ByIds -> node.id in mode.collapsedIds
                else -> false
            }
            val collapsed = hidesChildren && node.children.isNotEmpty()
            rows.add(
                TreeRowView(
                    nodeId = node.id,
                    title = node.title,
                    level = node.level,
                    sourceOffset = node.sourceOffset,
                    hasChildren = node.children.isNotEmpty(),
                    collapsed = collapsed,
                    isVirtual = node.isVirtual,
                ),
            )
            if (!hidesChildren) {
                node.children.forEach { walk(it, depth + 1, ancestorOpen = true) }
            }
        }
        roots.forEach { walk(it, ROOT_LEVEL, ancestorOpen = true) }
        return rows to hitIds.size
    }

    /** 分页切片：页码越界按夹取口径落到首尾页；窗口口径与可见序列同源，不另排顺序。 */
    private fun sliceWindow(
        rows: List<TreeRowView>,
        page: Int,
        pageSize: Int,
    ): PagingWindow {
        val total = rows.size
        val start = (page * pageSize).coerceIn(ROOT_LEVEL, total)
        val end = (start + pageSize).coerceAtMost(total)
        return PagingWindow(page = page, pageSize = pageSize, totalVisible = total, startIndex = start, endIndex = end)
    }
}
