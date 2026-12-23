package io.legado.app.core.compute

/**
 * 目录树折叠状态持久化与恢复纯规则内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：把「哪些节点折、哪些节点展」编码成可落库的紧凑串、换目录版本后按节点 id
 * 求交恢复、消失节点记录留作孤儿供回滚、新节点按默认态落位，都是给定节点表后的纯规则
 * 判定；本件不读时钟、不读写文件系统、不持有视图状态，不 import `android.*` 与
 * `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 * 落库读写（SQLite / 设置项）与树控件手势、渲染归接线层，本件只返回字符串与纯结构。
 *
 * 〔与 W46 目录树 / W66 锚点的职责边界〕
 * - W46 [CatalogTreeContract]：吃扁平行表，出层级树快照、可见行序列与分页窗口，管「层级与
 *   分页」；本件不建树、不展平可见行、不分页，只消费接线层映射来的 [FoldNode] 轻量节点表。
 * - W66 [ChapterAnchorIndex]：管「检索索引与锚对齐」，按标题 / 稳定锚反查章节；本件不做检索、
 *   不生成锚，折叠态只按 W46 的节点 id（`r` / `v` 前缀）引用，两套身份键互不混用。
 * - 本件唯一职责：折叠态的编解码、跨版本按 id 恢复、批量折展与「只留当前章路径」收口决策。
 *
 * 〔口径冻结〕
 * - 默认态二选一：全展开（偏离集 = 被收起的节点）或全折叠（偏离集 = 被展开的节点）；编码串
 *   只存「与默认态不同」的节点，全默认态落空偏离段。
 * - 树结构变动后：存活记录按节点 id 与当前树求交恢复；消失节点的折叠记录保留为孤儿不丢
 *   （供回滚 / 对照）；新节点一律落默认态，不猜历史折叠。
 * - 残缺 / 非法输入一律落封闭 sealed 分支：[FoldRestoreResult] 四态互斥，禁 `null` 兜底、
 *   禁静默丢记录、禁猜默认归属。
 */
object CatalogFoldState {

    /** 编码串模式码：默认全展开，偏离集记录被收起的节点。依据：与 W46 全展开口径一致。 */
    private const val MODE_EXPANDED: String = "E"

    /** 编码串模式码：默认全折叠，偏离集记录被展开的节点。依据：书架长目录默认只露卷级。 */
    private const val MODE_COLLAPSED: String = "C"

    /** 编码串分段分隔符：版本段 / 模式段 / id 段之间。依据：避开节点 id 内合法字符。 */
    private const val SECTION_SEPARATOR: String = ";"

    /** 编码串 id 列表分隔符：偏离集多条节点之间。依据：节点 id 不含逗号（W46 id 口径）。 */
    private const val ID_SEPARATOR: String = ","

    /** 编码串版本前缀：格式 `v<版本>;<模式>;<id,id,...>`；口径演进时升版本号并在解码侧兼容。 */
    private const val SCHEMA_VERSION: String = "1"

    /**
     * 孤儿记录条数上限。依据：一部典籍目录节点量级有限，超出说明持久化串跨了多个版本 /
     * 来源堆积；超限部分显式落入 `PartialRestored.dropped` 留痕，不静默截断也不无限膨胀。
     * 阈值集中此处，分支内不散落魔法数。
     */
    const val MAX_ORPHANS: Int = 256

    /** 默认态口径：决定偏离集里的 id 是「收起」还是「展开」。 */
    enum class FoldDefault {
        /** 默认全展开：偏离集 = 被收起的节点；不在偏离集的节点展开。 */
        AllExpanded,

        /** 默认全折叠：偏离集 = 被展开的节点；不在偏离集的节点收起。 */
        AllCollapsed,
    }

    /**
     * 折叠态输入节点（不可变纯数据；接线层由 W46 树快照映射而来，本件不反查树结构）。
     *
     * @param id 节点身份键，与 W46 [CatalogTreeContract.TreeNode.id] 同源；跨版本恢复按它求交。
     * @param volume 卷次名；`null` = 未标卷，按卷批量操作时不参与任何卷匹配。
     * @param parentId 父节点 id；根级为 `null`。祖先链沿它向上回溯。
     * @param hasChildren 是否存在直接子节点；叶子节点收起无视觉效果，批量操作时不计入目标。
     */
    data class FoldNode(
        val id: String,
        val volume: String?,
        val parentId: String?,
        val hasChildren: Boolean,
    )

    /**
     * 折叠态快照（不可变）。[collapsedIds] 为显式收起集合；默认态只影响编码时存哪些偏离项，
     * 不改变本集合的语义。
     *
     * @param defaultMode 编码落库时采用的默认态口径。
     * @param collapsedIds 当前处于收起态的节点 id 集合。
     */
    data class FoldState(
        val defaultMode: FoldDefault,
        val collapsedIds: Set<String>,
    )

    /**
     * 解码封闭结果：串合法解出默认态与偏离集；串非法落 [Invalid]，原因可回源展示。
     */
    sealed interface FoldDecodeResult {

        /** 解码成功：[deviationIds] 为与默认态不同的节点 id（已去重、已排序）。 */
        data class Decoded(
            val defaultMode: FoldDefault,
            val deviationIds: Set<String>,
        ) : FoldDecodeResult

        /** 编码串非法：版本不符 / 模式未知 / 分段残缺 / id 空白或重复；不猜默认态。 */
        data class Invalid(val reason: String) : FoldDecodeResult
    }

    /**
     * 恢复封闭四态：完整恢复 / 部分恢复 / 重置默认 / 数据不足，互斥禁 `null`。
     */
    sealed interface FoldRestoreResult {

        /**
         * 完整恢复：存活偏离记录全部按 id 对齐；[orphans] 为消失节点的折叠记录（未超上限，
         * 保留供回滚 / 对照）。
         */
        data class Restored(
            val state: FoldState,
            val orphans: List<String>,
        ) : FoldRestoreResult

        /**
         * 部分恢复：存活记录已对齐，孤儿超上限后超出部分列入 [dropped] 留痕；调用方不得把
         * 本态解释为完整恢复。
         */
        data class PartialRestored(
            val state: FoldState,
            val dropped: List<String>,
            val reason: String,
        ) : FoldRestoreResult

        /**
         * 重置：无持久化记录（空串 / null），按默认全展开重建；[reason] 说明重置由来。
         */
        data class Reset(
            val state: FoldState,
            val reason: String,
        ) : FoldRestoreResult

        /**
         * 数据不足 / 输入非法：编码串非法、当前树节点 id 重复等；本态不猜折叠态、不静默兜底。
         */
        data class InsufficientData(val reason: String) : FoldRestoreResult
    }

    /**
     * 批量折展封闭结果：决策生效 / 拒绝（卷次越界、目标为空等），拒绝原因可回源展示。
     */
    sealed interface FoldMutationResult {

        /** 批量决策已落到新折叠态；[state] 为不可变快照。 */
        data class Applied(val state: FoldState) : FoldMutationResult

        /** 决策被拒绝：卷次越界 / 目标节点为空 / 当前章不存在等；不改动原态。 */
        data class Rejected(val reason: String) : FoldMutationResult
    }

    /**
     * 编码：把折叠态按默认口径压成可落库的紧凑串。只存「与默认态不同」的节点；全默认态时
     * id 段为空。同输入两次调用产出同一串（确定性：id 按字典序排序后拼接）。
     *
     * @param state 待编码折叠态。
     * @param tree 当前节点表；全折叠默认态下需用它反推「被展开」的偏离集。
     */
    fun encode(state: FoldState, tree: List<FoldNode>): String {
        val universe = tree.map { it.id }.toSet()
        val deviation: Set<String> = when (state.defaultMode) {
            // 全展开默认：偏离集就是显式收起集合。
            FoldDefault.AllExpanded -> state.collapsedIds
            // 全折叠默认：偏离集 = 树内未收起（展开）的节点；树外残留 id 不进偏离段。
            FoldDefault.AllCollapsed -> universe - state.collapsedIds
        }
        val modeCode = if (state.defaultMode == FoldDefault.AllExpanded) MODE_EXPANDED else MODE_COLLAPSED
        val ids = deviation.filter { it.isNotBlank() }.sorted().joinToString(ID_SEPARATOR)
        return "v$SCHEMA_VERSION$SECTION_SEPARATOR$modeCode$SECTION_SEPARATOR$ids"
    }

    /**
     * 解码：把持久化串还原成默认态与偏离集。非法串落 [FoldDecodeResult.Invalid]，不抛异常、
     * 不返回 `null`。
     *
     * @param encoded 持久化串；`null` / 空白由 [restore] 走重置分支，本函数按非法串收口。
     */
    fun decode(encoded: String?): FoldDecodeResult {
        if (encoded.isNullOrBlank()) {
            return FoldDecodeResult.Invalid("编码串为空，无折叠记录可解码")
        }
        val sections = encoded.trim().split(SECTION_SEPARATOR)
        if (sections.size != 3) {
            return FoldDecodeResult.Invalid(
                "编码串分段残缺：须为 `v<版本>;<模式>;<id,id,...>`，实得 ${sections.size} 段",
            )
        }
        val (versionPart, modePart, idPart) = sections
        if (versionPart != "v$SCHEMA_VERSION") {
            return FoldDecodeResult.Invalid("编码串版本不符：期望 v$SCHEMA_VERSION，实得 $versionPart")
        }
        val defaultMode = when (modePart) {
            MODE_EXPANDED -> FoldDefault.AllExpanded
            MODE_COLLAPSED -> FoldDefault.AllCollapsed
            else -> return FoldDecodeResult.Invalid("编码串模式未知：$modePart（仅 $MODE_EXPANDED / $MODE_COLLAPSED）")
        }
        val tokens = if (idPart.isEmpty()) emptyList() else idPart.split(ID_SEPARATOR)
        val tokenError = validateTokens(tokens)
        if (tokenError != null) {
            return FoldDecodeResult.Invalid(tokenError)
        }
        return FoldDecodeResult.Decoded(
            defaultMode = defaultMode,
            deviationIds = tokens.map { it.trim() }.toSet(),
        )
    }

    /**
     * 跨版本恢复：解码持久化串 → 与当前树按节点 id 求交 → 存活记录落新态，消失节点留孤儿，
     * 新节点按默认态。空记录走重置；非法输入 / id 重复走数据不足；孤儿超上限走部分恢复。
     *
     * @param encoded 持久化串；`null` / 空白表示无历史记录。
     * @param tree 换版本后的当前节点表；id 须唯一，重复落 [FoldRestoreResult.InsufficientData]。
     */
    fun restore(encoded: String?, tree: List<FoldNode>): FoldRestoreResult {
        if (encoded.isNullOrBlank()) {
            val fresh = FoldState(defaultMode = FoldDefault.AllExpanded, collapsedIds = emptySet())
            return FoldRestoreResult.Reset(fresh, "无持久化折叠记录，按默认全展开重建")
        }

        val decoded = decode(encoded)
        if (decoded is FoldDecodeResult.Invalid) {
            return FoldRestoreResult.InsufficientData(decoded.reason)
        }
        val parsed = decoded as FoldDecodeResult.Decoded

        val currentIds = tree.map { it.id }
        val duplicate = firstDuplicate(currentIds)
        if (duplicate != null) {
            return FoldRestoreResult.InsufficientData(
                "当前树节点 id 重复：$duplicate，身份键不可撞，拒绝恢复折叠态",
            )
        }
        val universe = currentIds.toSet()

        val surviving = parsed.deviationIds.intersect(universe)
        val orphans = parsed.deviationIds.filter { it !in universe }

        if (orphans.size > MAX_ORPHANS) {
            val keptOrphans = orphans.take(MAX_ORPHANS)
            val dropped = orphans.drop(MAX_ORPHANS)
            val state = buildState(parsed.defaultMode, surviving, universe)
            return FoldRestoreResult.PartialRestored(
                state = state,
                dropped = dropped,
                reason = "孤儿记录 ${orphans.size} 条超上限 $MAX_ORPHANS，超出 ${dropped.size} 条留痕丢弃",
            )
        }

        val state = buildState(parsed.defaultMode, surviving, universe)
        return FoldRestoreResult.Restored(state = state, orphans = orphans)
    }

    /** 全部收起：所有含子节点的节点进入收起集合；叶子节点无可藏内容，不计入。 */
    fun collapseAll(tree: List<FoldNode>): FoldState {
        val collapsed = tree.filter { it.hasChildren }.map { it.id }.toSet()
        return FoldState(defaultMode = FoldDefault.AllExpanded, collapsedIds = collapsed)
    }

    /** 全部展开：收起集合清空；默认口径保留，便于再次编码时沿用原口径。 */
    fun expandAll(state: FoldState): FoldState =
        state.copy(collapsedIds = emptySet())

    /**
     * 按卷批量收起：把指定卷下含子节点的节点并入收起集合。卷次在树内无匹配落越界拒绝；
     * 卷下无可收起节点落目标为空拒绝；原态不被改动。
     */
    fun collapseByVolume(
        state: FoldState,
        tree: List<FoldNode>,
        volume: String,
    ): FoldMutationResult {
        val targets = volumeTargets(tree, volume) ?: return FoldMutationResult.Rejected(
            "卷次「$volume」在当前目录无匹配节点，卷次越界",
        )
        val collapsible = targets.filter { it.hasChildren }.map { it.id }
        if (collapsible.isEmpty()) {
            return FoldMutationResult.Rejected("卷次「$volume」下无可收起节点（全为叶子），批量目标为空")
        }
        return FoldMutationResult.Applied(state.copy(collapsedIds = state.collapsedIds + collapsible))
    }

    /**
     * 按卷批量展开：把指定卷下节点从收起集合移出。卷次无匹配落越界拒绝；卷下当前无收起
     * 节点落目标为空拒绝；原态不被改动。
     */
    fun expandByVolume(
        state: FoldState,
        tree: List<FoldNode>,
        volume: String,
    ): FoldMutationResult {
        val targets = volumeTargets(tree, volume) ?: return FoldMutationResult.Rejected(
            "卷次「$volume」在当前目录无匹配节点，卷次越界",
        )
        val targetIds = targets.map { it.id }.toSet()
        val removable = state.collapsedIds.intersect(targetIds)
        if (removable.isEmpty()) {
            return FoldMutationResult.Rejected("卷次「$volume」下当前无收起节点，批量目标为空")
        }
        return FoldMutationResult.Applied(state.copy(collapsedIds = state.collapsedIds - removable))
    }

    /**
     * 折到「只留当前章可见路径」：当前章及其全部祖先保持展开，其余旁支含子节点的节点一律
     * 收起。当前章 id 空白 / 在树内不存在落拒绝；原态不被改动。
     */
    fun collapseToPath(
        state: FoldState,
        tree: List<FoldNode>,
        currentNodeId: String,
    ): FoldMutationResult {
        if (currentNodeId.isBlank()) {
            return FoldMutationResult.Rejected("当前章 id 为空，无法定位可见路径")
        }
        val node = tree.firstOrNull { it.id == currentNodeId }
            ?: return FoldMutationResult.Rejected("当前章 $currentNodeId 在当前目录不存在，路径收口无锚点")
        val ancestorChain = ancestorChain(tree, node.parentId) + node.id
        val keepOpen = ancestorChain.toSet()
        val collapsed = tree.filter { it.hasChildren && it.id !in keepOpen }.map { it.id }.toSet()
        return FoldMutationResult.Applied(state.copy(collapsedIds = collapsed))
    }

    /**
     * 按默认口径由存活偏离集重建收起集合。全展开默认：存活即收起；全折叠默认：存活即展开，
     * 其余树内节点收起；新节点不在存活集，落默认态。
     */
    private fun buildState(
        defaultMode: FoldDefault,
        surviving: Set<String>,
        universe: Set<String>,
    ): FoldState {
        val collapsed = when (defaultMode) {
            FoldDefault.AllExpanded -> surviving
            FoldDefault.AllCollapsed -> universe - surviving
        }
        return FoldState(defaultMode = defaultMode, collapsedIds = collapsed)
    }

    /** 卷次匹配节点表；卷次空白 / 树内无该卷返回 `null`（越界分支由调用方收口）。 */
    private fun volumeTargets(tree: List<FoldNode>, volume: String): List<FoldNode>? {
        val query = volume.trim()
        if (query.isEmpty()) return null
        val hits = tree.filter { it.volume == query }
        return hits.ifEmpty { null }
    }

    /** 沿 parentId 向上回溯祖先链（含起点父级，不含入参节点自身）；遇环 / 断链即止。 */
    private fun ancestorChain(tree: List<FoldNode>, startParentId: String?): List<String> {
        val byParent = tree.associateBy { it.id }
        val chain = mutableListOf<String>()
        var cursor = startParentId
        val visited = mutableSetOf<String>()
        while (cursor != null && cursor !in visited) {
            visited.add(cursor)
            chain.add(cursor)
            cursor = byParent[cursor]?.parentId
        }
        return chain
    }

    /** id 列表校验：空白 token、含分隔符、重复项均为非法；返回首个问题原因，合法返回 `null`。 */
    private fun validateTokens(tokens: List<String>): String? {
        val seen = mutableSetOf<String>()
        tokens.forEachIndexed { index, raw ->
            val token = raw.trim()
            if (token.isEmpty()) {
                return "第 $index 个 id 为空白，节点身份键不可为空"
            }
            if (ID_SEPARATOR in token || SECTION_SEPARATOR in token) {
                return "第 $index 个 id「$token」含分隔符，身份键口径非法"
            }
            if (!seen.add(token)) {
                return "节点 id $token 在编码串内重复，身份键不可撞"
            }
        }
        return null
    }

    /** 返回列表中首个重复出现的 id；无重复返回 `null`。 */
    private fun firstDuplicate(ids: List<String>): String? {
        val seen = mutableSetOf<String>()
        ids.forEach { id ->
            if (!seen.add(id)) return id
        }
        return null
    }
}
