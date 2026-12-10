package io.legado.app.core.annotate

/**
 * 批注内检索状态机：条目模型 + 命中片段模型 + 封闭状态与事件，纯规则内核（零平台依赖，纯 JVM 可测）。
 *
 * 为什么归 core：「在批注引文与笔记文本上找关键词、记命中位置、按口径排序」是给定文本与时间戳后的
 * 纯规则判定；不读检索索引、不读皮肤与字号谱系、不起线程。输入接线、结果列表渲染、高亮墨色样式
 * 均归后置接线层，本件只持有模型、状态类型与阈值常量。
 *
 * 〔与既有 annotate 件的分工〕
 * - [AnnotationVisibilityFilter] / `AnnotationVisibilityState` 按类型 / 章节 / 批注员把条目藏起或放行，
 *   回答「哪些条目不显示」；本件回答「哪些条目命中关键词、命中在引文还是笔记的哪个区间」，两轴不重叠。
 * - `AnnotationThread` 的按作者检索作用于回复线程内的单作者回复列表；本件对象为批注条目表，
 *   在引文正文与笔记文本上做子串匹配，不复用线程件。
 * - `core/compute/SearchHitRanker.kt` 属典籍正文检索域（字段权重打分、密度与前置加权）；本件属批注域，
 *   口径为命中次数优先、再时间倒序、id 字典序兜底，分域并存，未互相调用（冲突矩阵见写码报告）。
 *
 * 〔口径冻结〕
 * - 匹配为子串匹配，不做词边界切分：关键词是某字段文本的连续子串即命中，大小写不敏感，重叠位置
 *   各自成条。
 * - 关键词空白、关键词短于最短长度、条目文本超上限均为显式拒绝分支，禁 `null` 兜底、禁默认值降级、
 *   禁静默截断结果集；截断时总数与丢弃条数随命中状态回报。
 * - 阈值集中在本对象常量区，KDoc 写明兜底理由，不在分支里散落魔法数。
 */
object AnnotationSearchState {

    /**
     * 关键词最短长度（字符数）。
     *
     * 兜底取值：规格切片与功能约束均未载明批注检索关键词最短长度（W21：规格无条目，记兜底理由）。
     * 单字符查询在中文批注上易产生大面积噪声命中；取 2 与常规短查询口径一致；短于该长度的查询
     * 整体落拒绝分支，不在内核里放宽匹配。
     */
    const val MIN_KEYWORD_LENGTH: Int = 2

    /**
     * 单条目文本上限（字符数，引文正文与笔记文本合计）。
     *
     * 兜底取值：规格未载明单条批注文本字数上限。常规批注为短句到短段，取 2000 覆盖日常量级；
     * 超限视为脏数据，整条检索落文本超上限拒绝，不由内核在匹配时截断字段。
     */
    const val MAX_ANNOTATION_TEXT_LENGTH: Int = 2000

    /**
     * 默认结果保留上限：排序后超过该上限的命中条目截断，截断条数与命中总数随命中状态回报。
     *
     * 兜底取值：规格未载明批注检索结果条数上限；取 50 对齐正文检索列表的常规展示量级
     * （`core/compute/SearchHitRanker.kt` 的默认上限同为 50，但本件为批注域独立常量，不复用其权重口径）。
     */
    const val MAX_RESULTS: Int = 50

    /**
     * 命中所在字段：批注引用的正文片段，或批注者写下的笔记文本。
     */
    enum class MatchField {
        /** 引文正文（批注锚定的原文片段）。 */
        Quote,

        /** 笔记文本（批注者写下的备注）。 */
        Note,
    }

    /**
     * 待检索批注条目（不可变纯数据；检索函数只读它，不就地改动）。
     *
     * @param id 条目唯一标识；排序兜底键，同次数同时间按其字典序稳定排序
     * @param quoteText 引文正文；参与关键词子串匹配
     * @param noteText 笔记文本；参与关键词子串匹配
     * @param createdAt 创建时间戳（毫秒）；同命中次数时按时间倒序
     */
    data class AnnotationEntry(
        val id: String,
        val quoteText: String,
        val noteText: String,
        val createdAt: Long,
    )

    /**
     * 命中片段：在所属字段文本上的半开区间 `[start, end)` 与片段原文。
     *
     * 下标为对应字段原文的字符下标，不跨字段折算；`text` 为原文该区间切片，大小写与原文一致，
     * 供上层高亮定位与回显核对。
     *
     * @param field 命中所在字段（引文 / 笔记）
     * @param start 命中起始下标（含）
     * @param end 命中结束下标（不含）
     * @param text 命中区间的原文切片
     */
    data class HitSnippet(
        val field: MatchField,
        val start: Int,
        val end: Int,
        val text: String,
    )

    /**
     * 单条命中批注：原始条目 + 该条目全部命中片段 + 命中次数。
     *
     * @param entry 原始条目，原值保留供回显
     * @param snippets 全部命中片段；同一字段的重叠位置各自成条，引文与笔记混排时按字段分组记录
     * @param hitCount 命中次数，等于 [snippets] 条数；排序首键
     */
    data class MatchedAnnotation(
        val entry: AnnotationEntry,
        val snippets: List<HitSnippet>,
        val hitCount: Int,
    )

    /**
     * 拒绝原因码：每条拒绝快照带原因码与可展示细节，不解释为「检索已完成」。
     */
    enum class RejectReason {
        /** 关键词为空串或纯空白。 */
        BlankKeyword,

        /** 关键词去除空白后短于 [MIN_KEYWORD_LENGTH]。 */
        KeywordTooShort,

        /** 某条目引文 + 笔记合计字符数超过 [MAX_ANNOTATION_TEXT_LENGTH]。 */
        TextTooLong,
    }

    /**
     * 检索封闭状态三态：已命中 / 无命中 / 拒绝；三态互斥，禁 `null`。
     */
    sealed interface SearchState {

        /**
         * 已命中：至少一条条目命中关键词；[matches] 为排序后保留条目，[totalCount] 为截断前命中总数，
         * [dropped] 为被上限截断的条数，截断不静默丢结果。
         *
         * @param matches 排序后保留的命中条目（命中次数优先 → 时间倒序 → id 字典序）
         * @param totalCount 截断前命中条目总数
         * @param dropped 因结果上限截断的条目数；未截断时为 0
         */
        data class Hit(
            val matches: List<MatchedAnnotation>,
            val totalCount: Int,
            val dropped: Int,
        ) : SearchState

        /**
         * 无命中：关键词与条目均通过校验，但没有任何片段匹配；[keyword] 回传原始关键词供空态展示。
         *
         * @param keyword 原始查询词
         */
        data class NoHit(val keyword: String) : SearchState

        /**
         * 拒绝：输入不成立（空白 / 过短 / 文本超限），不匹配任何条目；待上层修正后重试。
         *
         * @param reason 拒绝原因码
         * @param detail 可直接展示给上层核对的中文短句
         * @param offendingId 触发拒绝的条目标识；关键词类拒绝为 null
         */
        data class Rejected(
            val reason: RejectReason,
            val detail: String,
            val offendingId: String?,
        ) : SearchState
    }

    /**
     * 状态机输入事件：检索函数按事件口径消费，纯函数不持有事件队列。
     */
    sealed interface SearchEvent {

        /**
         * 提交一次检索关键词；由检索入口构造 [SearchState]。
         *
         * @param keyword 原始查询词
         */
        data class Submit(val keyword: String) : SearchEvent

        /** 重置：清空当前检索结果，回到待输入态；展示层消费，内核不保留历史状态。 */
        data object Reset : SearchEvent
    }
}
