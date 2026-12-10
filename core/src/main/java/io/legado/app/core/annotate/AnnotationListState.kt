package io.legado.app.core.annotate

/**
 * 批注列表分组与排序状态机：条目模型 + 分组键 / 排序键枚举 + 五态封闭结果 + 事件流，
 * 纯规则内核（零平台依赖，纯 JVM 可测；不读时钟、不持有视图、不 import `android.*` 与
 * `io.legado.app.ui.*`）。
 *
 * 为什么归 core：「一屏批注条目按章节 / 作者归成几组、组内按时间还是标识排、空组是否占坑」
 * 是不依赖阅读页、不依赖持久化的纯展示口径；本件只持有模型、状态类型与事件定义，建组、稳定
 * 排序、空组过滤与截断计数的纯函数实现见 [AnnotationListGrouper]。
 *
 * 〔与既有 annotate 件的分工〕
 * - [BookmarkCluster] 管「语义聚类」：章节邻近 / 时间邻近 / 名字相似三维并查集连通分量，
 *   出代表名与簇中心；它回答「哪些书签是同一话题」，不做展示分组、不做空组过滤。
 * - [HighlightLayerGrouping] 管「显隐夹层归组」：按位置与类型叠合分层，不区分作者、不按
 *   时间排序；层是显隐单位，不是列表展示组。
 * - [AnnotationThread] 管「回复线程树」：一条批注之下谁挂谁；按作者过滤作用于线程内部，
 *   不作用于整张批注列表。
 * - [AnnotationVisibilityFilter] 管「哪些条目被条件藏起」：出屏蔽快照，不做分组与定序。
 * 本件只回答「整张批注列表怎么分组、怎么排序、空组怎么计数」，不碰线程树、不碰语义相似、不碰
 * 屏蔽条件；四件同包、互不引用。
 *
 * 〔口径冻结〕
 * - 章节序号 0 起始；负值为脏数据。作者标识空白、创建时间非正（零或负）、条目标识空白均为
 *   显式封闭分支，整批拒绝并报出条目 id，禁 `null` 兜底、禁默认值降级、禁静默丢条目。
 * - 组内排序先按排序键，平局按标识字典序兜底；组间次序只由分组键决定，禁依赖 hash 序。
 * - 空组不进展示清单，但被过滤组数单独回报；条目超上限按入参原序截断并标 capped，不静默丢。
 */
object AnnotationListState {

    /**
     * 条目总数上限：结果条目超过此值时按入参原序保留前 [MAX_ENTRY_COUNT] 条，其余计入
     * droppedCount 并标 capped；超限不整批拒绝，保留可展示部分。
     *
     * 兜底取值（规格未载明批注列表条目上限）：已检索 `docs/落文-规格切片/` 全切片，均未约定
     * 列表条目条数；单书批注日常为数十至数百条，取 500 覆盖整本批注本翻阅场景，超出说明
     * 数据导入或累积失控，由上层分页收敛，内核不在分组时静默丢弃超出部分。阈值集中此处定义，
     * 不在分支里散落魔法数。
     */
    const val MAX_ENTRY_COUNT: Int = 500

    /** 默认组内排序键识别码：时间升序（同时间按标识字典序兜底定序）。 */
    const val DEFAULT_SORT_KEY_CODE: String = "time-asc"

    /**
     * 分组键：条目归组所依据的条目字段。
     */
    enum class GroupKey {
        /** 按章节下标分组：同章条目进同一组，组间按章节下标升序。 */
        ByChapter,

        /** 按作者分组：同一批注员条目进同一组，组间按作者字典序。 */
        ByAuthor,

        /** 不分组：全部条目进单一线性组，只做组内稳定排序。 */
        None,
    }

    /**
     * 组内排序键：决定同一组内条目先后；平局一律回退标识字典序，保证同输入两次调用次序一致。
     *
     * @property code 入口识别码；未登记码由分组器落排序键非法拒绝态
     */
    enum class EntrySortKey(val code: String) {
        /** 时间升序：创建时刻小者在前，同时间按标识字典序兜底。 */
        TimeAsc("time-asc"),

        /** 标识字典序：id 字典序小者在前，平局按创建时刻兜底。 */
        IdAsc("id-asc");

        companion object {
            /** 按入口识别码反查排序键；未登记码返回 null，由入口落非法拒绝态。 */
            fun fromCode(code: String): EntrySortKey? = values().firstOrNull { it.code == code }
        }
    }

    /**
     * 批注档位：条目重要级别；只随条目携带回显，不参与分组归并与组内 / 组间定序。
     *
     * @property code 入口识别码
     */
    enum class AnnotationTier(val code: String) {
        /** 普通档：常规划线批注。 */
        Normal("normal"),

        /** 重点档：作者标记为需回看的高亮批注。 */
        Highlight("highlight");

        companion object {
            /** 按入口识别码反查档位；未登记码返回 null，由入口落条目非法拒绝态。 */
            fun fromCode(code: String): AnnotationTier? = values().firstOrNull { it.code == code }
        }
    }

    /**
     * 待分组批注条目（不可变纯数据；分组器只读它，不就地改动任何字段）。
     *
     * @param id 条目唯一标识；同时间 / 同作者定序的兜底键，空白为脏数据
     * @param chapterIndex 0 起始章节下标；负值为脏数据
     * @param author 批注员标识；空白为脏数据
     * @param createdAt 创建时刻（毫秒时间戳）；非正（零或负）为脏数据
     * @param tier 批注档位；不参与定序，仅随条目携带
     */
    data class AnnotationEntry(
        val id: String,
        val chapterIndex: Int,
        val author: String,
        val createdAt: Long,
        val tier: AnnotationTier,
    )

    /**
     * 分组结果组：成员已按组内排序键排定；组键标签供上层回显，不参与定序。
     *
     * @param key 本组归属的分组键
     * @param label 组键回显标签：章节组形如 `章节 3`，作者组为作者标识，不分组组为 `全部批注`
     * @param chapterIndex 章节组携带的章节下标；作者组与不分组组为 null
     * @param author 作者组携带的作者标识；章节组与不分组组为 null
     * @param members 组内条目，已按组内排序键 + 标识兜底排定
     */
    data class AnnotationGroup(
        val key: GroupKey,
        val label: String,
        val chapterIndex: Int?,
        val author: String?,
        val members: List<AnnotationEntry>,
    ) {
        /** 组内条目条数；供空组核对与总数对账使用。 */
        val memberCount: Int get() = members.size
    }

    /**
     * 列表分组五态封闭结果：空 / 已分组 / 空组过滤 / 排序键非法拒绝 / 条目非法拒绝，五态互斥，
     * 禁 `null`。
     */
    sealed interface ListState {

        /**
         * 空：喂入条目为空，无对象可分组；初始占位与空输入同态，不解释为「已分组完毕」。
         */
        data object Empty : ListState

        /**
         * 已分组：全部合法条目归组完成，无空组被过滤、未发生截断（或截断已在 capped 标注）。
         *
         * @param groups 展示组清单，已按组间次序排定；空组不进此清单
         * @param groupCount 展示组数量，与 [groups] 条数一致
         * @param totalCount 进入展示清单的条目总数（截断后为保留条数）
         * @param capped 是否发生过超上限截断
         * @param droppedCount 被上限截断的条目条数；未截断为 0
         */
        data class Grouped(
            val groups: List<AnnotationGroup>,
            val groupCount: Int,
            val totalCount: Int,
            val capped: Boolean,
            val droppedCount: Int,
        ) : ListState

        /**
         * 空组过滤：按花名册归组后存在无成员的空组，空组不占展示位，被过滤组数单独回报。
         *
         * @param groups 展示组清单（不含空组），已按组间次序排定
         * @param filteredEmptyGroupCount 被过滤的空组数量
         * @param groupCount 展示组数量（不含空组）
         * @param totalCount 进入展示清单的条目总数
         * @param capped 是否发生过超上限截断
         * @param droppedCount 被上限截断的条目条数；未截断为 0
         */
        data class EmptyGroupsFiltered(
            val groups: List<AnnotationGroup>,
            val filteredEmptyGroupCount: Int,
            val groupCount: Int,
            val totalCount: Int,
            val capped: Boolean,
            val droppedCount: Int,
        ) : ListState

        /**
         * 排序键非法：入口传入的排序键识别码未登记，分组器不猜默认键、不静默降级；
         * 修正识别码后可重试。
         *
         * @param reason 非法原因中文短句，可直接展示给上层核对
         * @param offendingCode 触发非法的识别码；无码可报时为 null
         */
        data class RejectedInvalidSortKey(
            val reason: String,
            val offendingCode: String?,
        ) : ListState

        /**
         * 条目非法：条目字段缺失（标识空白 / 章节下标为负 / 作者空白 / 创建时间非正），
         * 整批拒绝；脏条目标识逐条报出，待数据补齐后重试，
         * 不解释为「已分组完毕」。
         *
         * @param reason 非法原因中文短句，可直接展示给上层核对
         * @param offendingIds 触发拒绝的条目标识清单，按输入原序
         */
        data class RejectedInvalidEntry(
            val reason: String,
            val offendingIds: List<String>,
        ) : ListState
    }

    /**
     * 分组事件流：状态机在分组各阶段产出的可追溯事件，供上层记录分组过程；与五态结果对应。
     */
    sealed interface ListEvent {

        /** 收到一批待分组条目，附带分组键与排序键识别码。 */
        data class BatchProvided(
            val entries: List<AnnotationEntry>,
            val groupKey: GroupKey,
            val sortKeyCode: String,
        ) : ListEvent

        /** 分组完成，产出展示组数与条目总数。 */
        data class GroupsResolved(val groupCount: Int, val totalCount: Int) : ListEvent

        /** 一批无成员的空组被过滤；[filteredEmptyGroupCount] 为被过滤组数。 */
        data class EmptyGroupsDropped(val filteredEmptyGroupCount: Int) : ListEvent

        /** 排序键识别码未登记被拒绝；[offendingCode] 为触发非法的识别码。 */
        data class SortKeyBlocked(val offendingCode: String?) : ListEvent

        /** 条目字段缺失被整批拒绝；[offendingIds] 为脏条目标识清单。 */
        data class EntriesRejected(val offendingIds: List<String>) : ListEvent

        /** 条目超上限被截断；[keptCount] 为保留条数，[droppedCount] 为截断条数。 */
        data class EntryCapped(val keptCount: Int, val droppedCount: Int) : ListEvent
    }
}
