package io.legado.app.core.annotate

/**
 * 同章相邻批注区间合并状态机：批注模型 + 合并段模型 + 三态封闭结果 + 事件流，纯规则内核
 * （零平台依赖，纯 JVM 可测；不读时钟、不持有视图、不 import `android.*` 与 `io.legado.app.ui.*`）。
 *
 * 为什么归 core：「同一章内首尾相接 / 重叠的批注区间要不要折成一段、段内作者与笔记怎么归集」
 * 是不依赖阅读页、不依赖持久化的纯区间口径；本件只持有模型、状态类型与事件定义，相邻判定、
 * 分组归集、稳定排序的纯函数实现见 [AnnotationMerger]。
 *
 * 〔与既有 annotate 件的分工〕
 * - [AnnotationListGrouper] 管「整张批注列表怎么分组展示」：按章节 / 作者 / 不分组建展示组；
 *   本件管「同章区间相邻 / 重叠的批注折成一个物理段」，产出的段是区间合并单位，不是展示分组。
 * - [AnnotationExport] 管「同段重复标注按书名 + 章节 + 原文片段去重并累加次数」，面向导出
 *   Markdown；本件不碰摘录原文、不写导出格式，消费已钉稳的区间批注纯数据。
 * - [AnnotationThread] 管「一条批注之下的回复线程树与同作者连发折叠」，折叠键是时间窗；
 *   本件折叠键是字符区间相邻 / 重叠，不重建父子树、不按时间归段。
 * - [HighlightLayerGrouping] 管「显隐夹层按位置与类型叠合分层」，层不区分作者；本件件段保留
 *   作者集与按作者分组的笔记，不归并成显隐层。
 * 五件同包、互不引用。
 *
 * 〔口径冻结〕
 * - 章节下标 0 起始；合并只在同一 [AnnotationNote.chapterIndex] 内发生，跨章即使区间首尾
 *   相接也各自成段，绝不跨章合并。
 * - 可并入条件：同章且下一段起下标 ≤ 当前段止下标 + [ADJACENT_GAP_TOLERANCE]；重叠（起下标
 *   小于当前段止下标）同样满足。
 * - 段内作者按字典序去重；笔记文本按作者分组、按入段先后保序保留，合并过程禁静默丢笔记。
 * - 起止倒序 / 下标为负、同一标识跨章出现、同标识重复均为显式封闭拒绝分支，禁 `null` 兜底、
 *   禁默认值降级；被拒绝的原始条目在原因串里留痕，不猜测归并位置。
 */
object AnnotationMergeState {

    /**
     * 相邻间隙容差（字符）：同章两段区间起点相距不超过此值即可并入同一段；超出即另起一段。
     *
     * 规格核对（W21）：已检索 `docs/落文-规格切片/` 全部切片与
     * `docs/落文-规格切片/落文-原文-04-八项新功能.md` §8「注释/批注播放」（range 示例为
     * `[0,120]` 与 `[120,280]` 首尾相接），规格未约定批注字符区间合并的间隙容差，故取兜底值。
     * 兜底取值 1 字符：字符偏移在片段切分边界上存在 ±1 误差，保留 1 字符松量；相隔 2 字及以上
     * 视为两段独立批注，不折并。阈值集中此处定义，不在分支里散落魔法数。
     */
    const val ADJACENT_GAP_TOLERANCE: Int = 1

    /**
     * 待合并批注（不可变纯数据；拒绝分支也保留原值，供上层回显核对）。
     *
     * @param id 批注唯一标识；跨章重复 / 同章重复均为拒绝分支
     * @param chapterIndex 章节下标（0 起始）；合并只在同章内发生
     * @param start 区间起下标（字符偏移，非负）
     * @param end 区间止下标（字符偏移，不小于 [start]）
     * @param author 批注作者；段内作者集按字典序去重
     * @param note 笔记文本；按作者分组、保序保留，合并不删改单条原文
     */
    data class AnnotationNote(
        val id: String,
        val chapterIndex: Int,
        val start: Int,
        val end: Int,
        val author: String,
        val note: String,
    )

    /**
     * 合并段：同章首尾相接 / 重叠的批注折成一段；段内原始条目原样保留，可展开还原。
     *
     * @param chapterIndex 所属章节下标；一段只属一章，跨章条目另起一段
     * @param start 段起点（段内最小起下标）
     * @param end 段终点（段内最大止下标）
     * @param authors 段内作者集，字典序升序去重；不含重复作者
     * @param notesByAuthor 笔记按作者分组，组内按入段先后保序；作者键首次出现的次序不依赖 hash 序
     * @param sourceIds 段内原始批注标识清单，按段内次序保留；用于回溯不丢条目
     */
    data class MergedAnnotationSegment(
        val chapterIndex: Int,
        val start: Int,
        val end: Int,
        val authors: List<String>,
        val notesByAuthor: Map<String, List<String>>,
        val sourceIds: List<String>,
    ) {
        /** 段内原始批注条数。 */
        val memberCount: Int get() = sourceIds.size

        /** 段内全部笔记文本（按作者分组顺序展平）；条数与 [memberCount] 一致，合并不丢笔记。 */
        val allNotes: List<String>
            get() = notesByAuthor.values.flatten()
    }

    /**
     * 合并封闭结果：已合并 / 无可合并 / 拒绝 三态互斥，禁 `null`。
     */
    sealed interface MergeState {

        /**
         * 已成段合并：至少两条批注并入同一段；[segments] 为最终段清单，已按章节下标与起下标
         * 升序排定。
         *
         * @param segments 合并段清单；每段成员见 [MergedAnnotationSegment.sourceIds]
         * @param mergedCount 被合并掉的条数 = 原始条目数 − 段数；单条自成段不计入
         * @param events 本次合并产出的可追溯事件流，供上层记录成段过程
         */
        data class Merged(
            val segments: List<MergedAnnotationSegment>,
            val mergedCount: Int,
            val events: List<MergeEvent>,
        ) : MergeState

        /**
         * 无可合并：输入合法，但没有任何两条满足相邻 / 重叠条件；每条批注自成一段，段数等于
         * 原始条目数（空输入也落此态，段清单为空）。
         *
         * @param segments 各自独立的段清单；空输入时为空表
         * @param reason 无可合并原因中文短句，可直接展示给上层核对
         */
        data class NonMergeable(
            val segments: List<MergedAnnotationSegment>,
            val reason: String,
        ) : MergeState

        /**
         * 拒绝态父接口：数据非法，整批不并入任何段；原值在原因串留痕，待数据补齐后可重试。
         */
        sealed interface Rejected : MergeState {
            /** 非法原因中文短句，可直接展示给上层核对。 */
            val reason: String

            /** 触发拒绝的条目标识清单；无标识可指认时为空表。 */
            val offendingIds: List<String>
        }

        /**
         * 起止倒序 / 下标为负：区间口径非法，无法判定相邻关系，整批拒绝。
         *
         * @param offendingIds 触发非法的条目标识清单
         * @param start 触发条目记录的起下标
         * @param end 触发条目记录的止下标
         */
        data class ReversedInterval(
            override val reason: String,
            override val offendingIds: List<String>,
            val start: Int,
            val end: Int,
        ) : Rejected

        /**
         * 同一标识跨章出现：无法判定两条是否同一条批注，整批拒绝；不由内核猜归属章节。
         *
         * @param offendingIds 触发非法的条目标识清单（重复标识本身）
         * @param chapterA 重复标识出现的第一个章节下标
         * @param chapterB 重复标识出现的另一个章节下标
         */
        data class CrossChapterDuplicate(
            override val reason: String,
            override val offendingIds: List<String>,
            val chapterA: Int,
            val chapterB: Int,
        ) : Rejected

        /**
         * 同章标识重复：同时间 / 同章下无法确定先后次序，整批拒绝；不静默保留后一条覆盖前一条。
         *
         * @param offendingIds 重复出现的条目标识清单
         */
        data class DuplicateId(
            override val reason: String,
            override val offendingIds: List<String>,
        ) : Rejected
    }

    /**
     * 合并事件流：状态机在成段各阶段产出的可追溯事件，与三态结果对应。
     */
    sealed interface MergeEvent {

        /** 收到一批待合并批注，附带原始条数。 */
        data class BatchProvided(val noteCount: Int) : MergeEvent

        /** 开启一个新合并段；[chapterIndex] 为该段所属章节。 */
        data class SegmentOpened(val sourceId: String, val chapterIndex: Int) : MergeEvent

        /** 一条批注并入既有段；[sourceId] 为被并入标识，[intoSourceId] 为段内首条标识。 */
        data class SegmentExtended(val sourceId: String, val intoSourceId: String) : MergeEvent

        /** 一个合并段收尾；[memberCount] 为段内原始条数。 */
        data class SegmentClosed(val sourceIds: List<String>, val memberCount: Int) : MergeEvent

        /** 整批被拒绝；[reason] 为拒绝原因中文短句。 */
        data class BatchRejected(val reason: String) : MergeEvent
    }
}
