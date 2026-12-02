package io.legado.app.core.index

/**
 * 目录「当前位置定位与展开路径裁决」纯规则内核：吃已压平的目录条目表 + 阅读游标，裁决当前落在哪一条、
 * 该把哪条祖先链展开、每行处于展开 / 折叠 / 当前哪一态、全书已读比例，并把双口径与手动 / 自动冲突逐条留痕。
 *
 * 为什么归 core/index：定位、祖先链回溯、折叠优先级裁决都是给定快照后的纯拓扑 / 数值规则，可在纯 JVM 下单测；
 * 本件不持有视图状态、不读时钟、不读网络、不就地改动入参集合，不依赖平台包与视觉层包（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。树抓取、面板渲染、折叠记忆持久化归接线层，本件只出裁决结果。
 *
 * 〔口径冻结〕
 * 1. 章号 = 扁平表 0 起始下标；章内百分比 ∈ [0,100]，缺失 / NaN 按「未知」处理，不猜默认值。
 * 2. 双口径冲突时以章号为准：百分比只在 100% 收尾边界上建议「下一条」，建议与章号不一致进冲突留痕，不改判当前条。
 * 3. 手动折叠优先于自动展开：被手动折叠的祖先保持折叠，自动展开只作用于未被手动折叠的祖先，且标「临时展开」，
 *    接线层点击收起时不写回折叠记忆。
 * 4. 祖先链回溯：从当前项向前找最近的 level-1 祖先，逐级上溯到根；祖先序列根 → 父，不含当前项本身。
 * 5. 越界 / 空表 / 层级非法一律落封闭 sealed 分支，附降级建议（夹持下标），禁 `null` 兜底、禁抛运行时异常。
 *
 * 〔规章自定兜底，逐条可回源到本件 KDoc〕
 * - 章内百分比缺失：按未知处理，进度比例退化为「当前下标 / 条目总数」，冲突记 [PositionConflict.PercentMissing]。
 * - 当前项落在卷 / 节标题（含子项）上：当前条就是该标题本身，层级原样保留；附加百分比视为挂在标题上的读数，
 *   记 [PositionConflict.PercentOnHeader]，不把读数下沉到第一条子项。
 * - 全部手动折叠：祖先自动展开全部让位手动态，逐条记 [PositionConflict.ManualOverridesAuto]，不留自动展开痕。
 * - 跨卷边界：祖先链逐层出表回溯，跨卷祖先一视同仁进展开集合，不因换卷截断。
 * - 空目录：落 [TocPositionResult.EmptyCatalog]，上层必须走空态分支，不猜默认条目。
 * - 只有一层目录：祖先链为空，展开集合只含当前条自身（若其为可展开节点），裁决不崩。
 * - 重复起始位置：定位走章号下标，不依赖起始位置；重复只留痕 [PositionConflict.DuplicateStartPosition]，
 *   先出现的条目为准，不静默改名。
 */
object TocPositionTracker {

    /** 根级层级号：0 = 顶层，与 [TocFlattener.ROOT_LEVEL] 口径一致。 */
    const val ROOT_LEVEL: Int = 0

    /** 百分比下界：章内读数小于此值夹持到 0；取值为纯数值边界，无规格行号，属兜底常量。 */
    const val PERCENT_FLOOR: Double = 0.0

    /** 百分比上界：章内读数大于此值夹持到 100；取值为纯数值边界，属兜底常量。 */
    const val PERCENT_CEIL: Double = 100.0

    /** 收尾边界百分比：达到此值视为本章读完，百分比口径建议落到下一条；100% 为章内读数满格语义。 */
    const val PERCENT_FINISHED: Double = 100.0

    /**
     * 已压平目录条目（不可变纯数据快照；调用方构造后传入，本件不就地改任何字段）。
     *
     * @param id 确定性条目 id：折叠 / 展开交互按 id 回传；同一份目录内必须唯一、不得为空串。
     * @param title 标题原文；展示层去空白，本件保留原文不改写。
     * @param level 条目层级；0 = 顶层（卷），越大越靠内（章 / 节）。
     * @param startPosition 条目起始阅读位置（字符偏移 / 进度游标）；用于已读核对与重复位置留痕。
     * @param childRange 直接子项在扁平表中的闭区间下标；叶子条目用 [IntRange.EMPTY]。
     */
    data class TocPositionItem(
        val id: String,
        val title: String,
        val level: Int,
        val startPosition: Long,
        val childRange: IntRange,
    )

    /**
     * 阅读游标（不可变）。
     *
     * @param chapterIndex 章号：扁平表 0 起始下标；越界由结果分支显式承接。
     * @param chapterPercent 章内百分比 ∈ [0,100]；null = 未给，NaN / 越界值在裁决内归一，不回写入参。
     */
    data class ReadingCursor(
        val chapterIndex: Int,
        val chapterPercent: Double? = null,
    )

    /** 条目已读态：已读 / 当前 / 未读。 */
    enum class ReadState {
        Read,
        Current,
        Unread,
    }

    /** 条目节点态：叶子 / 已展开 / 折叠。 */
    enum class NodeState {
        Leaf,
        Expanded,
        Folded,
    }

    /**
     * 单行裁决结果（不可变）。
     *
     * @param id 对应 [TocPositionItem.id]。
     * @param index 在扁平表中的 0 起始下标。
     * @param level 原始层级，回源用。
     * @param state 节点态：叶子 / 展开 / 折叠。
     * @param isCurrent 是否当前阅读条。
     * @param manuallyCollapsed 是否在用户手动折叠集合内（手动优先）。
     * @param temporarilyExpanded 是否自动展开的临时态：未持久化，接线层收起时不写回折叠记忆。
     * @param readState 已读 / 当前 / 未读。
     */
    data class ItemDisplay(
        val id: String,
        val index: Int,
        val level: Int,
        val state: NodeState,
        val isCurrent: Boolean,
        val manuallyCollapsed: Boolean,
        val temporarilyExpanded: Boolean,
        val readState: ReadState,
    )

    /**
     * 冲突 / 异常留痕封闭结果：双口径不一致、手动压自动、百分比缺失、读数挂标题、起始位置重复。
     * 各态互斥一条记录，上层按类型分别提示或静默消化，禁把异常吞成默认值。
     */
    sealed interface PositionConflict {

        /** 章号口径与百分比收尾口径不一致：以章号为准，[percentSuggestedIndex] 仅留痕。 */
        data class PercentIndexMismatch(
            val chapterIndex: Int,
            val percentSuggestedIndex: Int,
            val reason: String,
        ) : PositionConflict

        /** 手动折叠压过自动展开：该祖先保持折叠，自动展开未生效。 */
        data class ManualOverridesAuto(
            val id: String,
            val reason: String,
        ) : PositionConflict

        /** 章内百分比缺失或非数值：进度退化为下标口径。 */
        data class PercentMissing(val reason: String) : PositionConflict

        /** 读数挂在卷 / 节标题上：标题本身为当前条，读数不下沉子项。 */
        data class PercentOnHeader(
            val index: Int,
            val level: Int,
            val reason: String,
        ) : PositionConflict

        /** 起始位置重复：定位不依赖该字段，先出现条目为准，重复条目标记留痕。 */
        data class DuplicateStartPosition(
            val id: String,
            val startPosition: Long,
        ) : PositionConflict
    }

    /**
     * 定位裁决封闭结果：定位成功 / 空目录 / 章号越界 / 层级非法 四态互斥，禁 `null`。
     */
    sealed interface TocPositionResult {

        /**
         * 定位成功。
         *
         * @param currentIndex 当前条下标。
         * @param currentId 当前条 id。
         * @param ancestorIds 祖先路径（根 → 父，不含当前条），供展开定位。
         * @param expansionIds 应展开集合：祖先链 + 当前条；接线层据此合并到展开记忆。
         * @param displays 每行裁决结果，顺序与入参表一致（稳定序，不重排）。
         * @param progressRatio 全书已读比例 ∈ [0,1]；百分比缺失时按下标口径算。
         * @param conflicts 冲突 / 异常留痕列表，空表表示无冲突。
         */
        data class Located(
            val currentIndex: Int,
            val currentId: String,
            val ancestorIds: List<String>,
            val expansionIds: List<String>,
            val displays: List<ItemDisplay>,
            val progressRatio: Double,
            val conflicts: List<PositionConflict>,
        ) : TocPositionResult

        /** 空目录态：条目表为空；不猜默认条目，上层必须走空态分支。 */
        data class EmptyCatalog(val reason: String) : TocPositionResult

        /**
         * 章号越界态：下标小于 0 或大于末条。
         *
         * @param chapterIndex 越界章号原文回传。
         * @param itemCount 条目总数，供上层核对。
         * @param suggestedClampIndex 降级建议夹持下标：上溢夹末条，下溢夹首条；接线层可选用，不强制。
         */
        data class OutOfRange(
            val chapterIndex: Int,
            val itemCount: Int,
            val suggestedClampIndex: Int,
            val reason: String,
        ) : TocPositionResult

        /** 层级非法态：出现负层级；规则下找不到安全归属，上层走提示 / 人工修正分支。 */
        data class MalformedStructure(
            val index: Int,
            val level: Int,
            val reason: String,
        ) : TocPositionResult
    }

    /**
     * 定位裁决门面：空表拦截 → 层级校验 → 章号越界校验 → 百分比归一 → 祖先链回溯 → 逐行裁决 → 比例与留痕。
     * 本函数纯：不读时钟 / 网络，不抛运行时异常，不就地改动入参列表与集合；同输入两次调用结果逐项一致。
     *
     * @param items 已压平条目表，顺序即目录顺序。
     * @param cursor 阅读游标（章号 + 可选章内百分比）。
     * @param manualCollapsedIds 用户手动折叠集合；与自动展开冲突时手动优先。
     * @param autoExpand 是否启用自动展开祖先链；false 时祖先不进临时展开集合。
     */
    fun track(
        items: List<TocPositionItem>,
        cursor: ReadingCursor,
        manualCollapsedIds: Set<String>,
        autoExpand: Boolean,
    ): TocPositionResult {
        if (items.isEmpty()) {
            return TocPositionResult.EmptyCatalog("目录为空：无卷 / 章 / 节目录条目可定位")
        }

        val malformed = validateLevels(items)
        if (malformed != null) {
            return malformed
        }

        val lastIndex = items.lastIndex
        if (cursor.chapterIndex < 0 || cursor.chapterIndex > lastIndex) {
            val clamp = if (cursor.chapterIndex < 0) 0 else lastIndex
            return TocPositionResult.OutOfRange(
                chapterIndex = cursor.chapterIndex,
                itemCount = items.size,
                suggestedClampIndex = clamp,
                reason = "章号 ${cursor.chapterIndex} 越界：条目总数 ${items.size}，建议夹持到下标 $clamp",
            )
        }

        val conflicts = mutableListOf<PositionConflict>()
        val percent = normalizePercent(cursor.chapterPercent, conflicts)

        val current = items[cursor.chapterIndex]
        val percentSuggestedIndex = percentSuggestedIndex(cursor.chapterIndex, percent, lastIndex)
        if (percentSuggestedIndex != cursor.chapterIndex) {
            conflicts += PositionConflict.PercentIndexMismatch(
                chapterIndex = cursor.chapterIndex,
                percentSuggestedIndex = percentSuggestedIndex,
                reason = "百分比 100% 收尾建议落到第 $percentSuggestedIndex 条，章号口径优先，当前仍定第 ${cursor.chapterIndex} 条",
            )
        }

        val isHeader = current.childRange != IntRange.EMPTY
        if (percent != null && isHeader) {
            conflicts += PositionConflict.PercentOnHeader(
                index = cursor.chapterIndex,
                level = current.level,
                reason = "读数挂在第 ${cursor.chapterIndex} 条标题（层级 ${current.level}）上，标题本身为当前条，读数不下沉子项",
            )
        }

        val ancestorIds = traceAncestors(items, cursor.chapterIndex)
        val ancestorIdSet = ancestorIds.toSet()
        val expansionIds = if (autoExpand) ancestorIds + current.id else listOf(current.id)

        recordDuplicateStartPositions(items, conflicts)

        val displays = items.mapIndexed { index, item ->
            val manuallyCollapsed = item.id in manualCollapsedIds
            val inAncestorChain = item.id in ancestorIdSet
            val temporarilyExpanded = autoExpand && inAncestorChain && !manuallyCollapsed
            val nodeState = when {
                item.childRange == IntRange.EMPTY -> NodeState.Leaf
                manuallyCollapsed -> NodeState.Folded
                temporarilyExpanded -> NodeState.Expanded
                else -> NodeState.Folded
            }
            if (manuallyCollapsed && inAncestorChain && autoExpand) {
                conflicts += PositionConflict.ManualOverridesAuto(
                    id = item.id,
                    reason = "祖先「${item.id}」被手动折叠，自动展开让位手动态，收起不写回折叠记忆",
                )
            }
            val readState = when {
                index < cursor.chapterIndex -> ReadState.Read
                index == cursor.chapterIndex -> ReadState.Current
                else -> ReadState.Unread
            }
            ItemDisplay(
                id = item.id,
                index = index,
                level = item.level,
                state = nodeState,
                isCurrent = index == cursor.chapterIndex,
                manuallyCollapsed = manuallyCollapsed,
                temporarilyExpanded = temporarilyExpanded,
                readState = readState,
            )
        }

        val progressRatio = computeProgressRatio(cursor.chapterIndex, percent, items.size)

        return TocPositionResult.Located(
            currentIndex = cursor.chapterIndex,
            currentId = current.id,
            ancestorIds = ancestorIds,
            expansionIds = expansionIds,
            displays = displays,
            progressRatio = progressRatio,
            conflicts = conflicts,
        )
    }

    /** 层级校验：负层级即非法；其余层级断档由上游压平件承接，本件不二次猜父级。 */
    private fun validateLevels(items: List<TocPositionItem>): TocPositionResult.MalformedStructure? {
        items.forEachIndexed { index, item ->
            if (item.level < ROOT_LEVEL) {
                return TocPositionResult.MalformedStructure(
                    index = index,
                    level = item.level,
                    reason = "第 $index 条层级 ${item.level} 小于根级 $ROOT_LEVEL，目录结构非法",
                )
            }
        }
        return null
    }

    /**
     * 百分比归一：null / NaN → 未知（记 [PositionConflict.PercentMissing]）；负值夹 0，超界夹 100。
     * 归一不回写入参，只在本函数内产出裁决用值。
     */
    private fun normalizePercent(raw: Double?, conflicts: MutableList<PositionConflict>): Double? {
        if (raw == null) {
            conflicts += PositionConflict.PercentMissing("章内百分比未提供，进度退化为下标口径")
            return null
        }
        if (raw.isNaN()) {
            conflicts += PositionConflict.PercentMissing("章内百分比为 NaN，按未知处理，进度退化为下标口径")
            return null
        }
        if (raw.isInfinite()) {
            conflicts += PositionConflict.PercentMissing("章内百分比为无穷值，按未知处理，进度退化为下标口径")
            return null
        }
        return when {
            raw < PERCENT_FLOOR -> PERCENT_FLOOR
            raw > PERCENT_CEIL -> PERCENT_CEIL
            else -> raw
        }
    }

    /**
     * 百分比收尾口径：满格且非末条时建议下一条；其余情形与章号同位。建议值仅用于冲突留痕，不改判当前条。
     */
    private fun percentSuggestedIndex(chapterIndex: Int, percent: Double?, lastIndex: Int): Int {
        if (percent == null) return chapterIndex
        if (percent >= PERCENT_FINISHED && chapterIndex < lastIndex) return chapterIndex + 1
        return chapterIndex
    }

    /**
     * 祖先链回溯：从当前条向前逐级找 level-1 最近祖先；序列根 → 父。
     * 层级断档时回溯在缺层处停止，不猜中间父级（与压平件校验口径一致）。
     */
    private fun traceAncestors(items: List<TocPositionItem>, currentIndex: Int): List<String> {
        val ancestors = mutableListOf<String>()
        var neededLevel = items[currentIndex].level - 1
        var cursor = currentIndex - 1
        while (cursor >= 0 && neededLevel >= ROOT_LEVEL) {
            val candidate = items[cursor]
            if (candidate.level == neededLevel) {
                ancestors.add(0, candidate.id)
                neededLevel -= 1
            }
            cursor -= 1
        }
        return ancestors
    }

    /** 重复起始位置留痕：同一起始位置出现多次时，后续重复条进留痕表；先出现条目为准。 */
    private fun recordDuplicateStartPositions(
        items: List<TocPositionItem>,
        conflicts: MutableList<PositionConflict>,
    ) {
        val seen = mutableSetOf<Long>()
        items.forEach { item ->
            if (!seen.add(item.startPosition)) {
                conflicts += PositionConflict.DuplicateStartPosition(
                    id = item.id,
                    startPosition = item.startPosition,
                )
            }
        }
    }

    /**
     * 进度比例：带读数 = (下标 + 读数占比) / 总数；读数未知 = 下标 / 总数；结果夹在 [0,1]。
     * 末条满格时比例为 1，首条未读为 0，边界不越界。
     */
    private fun computeProgressRatio(chapterIndex: Int, percent: Double?, total: Int): Double {
        if (total <= 0) return 0.0
        val fraction = if (percent == null) 0.0 else percent / PERCENT_CEIL
        val raw = (chapterIndex + fraction) / total
        return when {
            raw < 0.0 -> 0.0
            raw > 1.0 -> 1.0
            else -> raw
        }
    }
}
