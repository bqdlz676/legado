package io.legado.app.ui.highlight

/**
 * 一条跨章高亮检索命中：定位到某章正文半开区间 [start, end)，附带五档标记与片段摘要。
 *
 * 为什么存在：检索跳转列表与「上一条 / 下一条」定位都要按同一结构回传命中位置；把章节索引、
 * 偏移、档位、摘要钉进不可变数据类，消费方只读不改，避免定位状态散落在 ViewModel 字段里。
 *
 * @property chapterIndex 章节在全书目录中的下标，从 0 起；跨章排序先按它升序。
 * @property start 命中区间正文偏移下界（含），字符偏移，0 起始。
 * @property end 命中区间正文偏移上界（不含），半开区间。
 * @property mark 本命中挂的五档标记之一；档位口径以 [HighlightMark] 为准，不另立档位。
 * @property snippet 命中处周边的片段摘要，供结果列表预览；不含省略号之外的渲染决策。
 */
data class HighlightHit(
    val chapterIndex: Int,
    val start: Int,
    val end: Int,
    val mark: HighlightMark,
    val snippet: String,
)

/** 检索拒绝原因；每个分支对应一类显式边界，禁止用 null 或静默降级兜底。 */
enum class HighlightHitRejectReason {
    /** 查询串归一化后为空；检索入口统一落 [HighlightHitState.EmptyQuery]，本原因供事件归一层显式报错使用。 */
    EMPTY_QUERY,

    /** 查询串长度超过 [HighlightHitResolver.MAX_QUERY_LENGTH]，整次检索不触发。 */
    QUERY_TOO_LONG,

    /** 候选区间起止非法：负偏移、起 ≥ 止，或上界超出本章正文长度。 */
    INVALID_RANGE,
}

/**
 * 检索输入的一章正文与其已落档区间候选；检索器只读，不改写既有标记。
 *
 * @property chapterIndex 章节下标，从 0 起；与目录顺序一致。
 * @property text 本章正文；候选区间偏移都落在本串下标范围内。
 * @property spans 本章已落档的候选区间；是否被查询串命中由检索器逐条判定。
 */
data class HighlightHitSource(
    val chapterIndex: Int,
    val text: String,
    val spans: List<HighlightSpanCandidate>,
)

/**
 * 候选区间：一段已落档正文及其档位；区间内文本是否被查询串命中由检索器匹配。
 *
 * @property start 区间下界（含）。
 * @property end 区间上界（不含）。
 * @property mark 五档标记之一；重叠去重时按 [HighlightMark.priority] 取高。
 */
data class HighlightSpanCandidate(
    val start: Int,
    val end: Int,
    val mark: HighlightMark,
)

/**
 * 检索状态机事件；消费方把输入动作归一成事件后交给 resolver 收敛，状态机本身不监听输入框。
 */
sealed interface HighlightHitEvent {

    /** 提交 / 修改查询串；resolver 据此重新检索。 */
    data class QueryEntered(
        /** 原始查询串；空白与超长由 resolver 归一与拒绝。 */
        val query: String,
    ) : HighlightHitEvent

    /** 定位到下一条命中；已在末条时停留末条，不越界。 */
    object MoveNext : HighlightHitEvent

    /** 定位到上一条命中；已在首条时停留首条，不越界。 */
    object MovePrevious : HighlightHitEvent

    /** 清空查询；回到空查询态，不保留上一轮定位。 */
    object Cleared : HighlightHitEvent
}

/**
 * 跨章高亮区间检索命中状态机的全部状态；消费方必须穷尽分支，禁漏分支后回退默认值。
 *
 * 生命周期：[EmptyQuery] → [Searching] → 终态（[HitsFound] / [NoHits] /
 * [Capped] / [Rejected]）；定位事件只在 [HitsFound] 与 [Capped] 内移动当前下标。
 */
sealed interface HighlightHitState {

    /** 空查询：尚未输入有效查询串，不触发检索。 */
    object EmptyQuery : HighlightHitState

    /** 检索中：查询已提交、结果尚未收敛的过渡态；resolver 纯函数直接出终态，本态供外层异步编排占位。 */
    object Searching : HighlightHitState

    /** 有命中：命中列表按章节升序、同章偏移升序排好，[currentIndex] 指向当前定位条目。 */
    data class HitsFound(
        /** 去重排序后的命中条目；长度与 [totalCount] 一致。 */
        val hits: List<HighlightHit>,
        /** 命中总数，与 [hits] 长度一致。 */
        val totalCount: Int,
        /** 当前定位下标，取值 0..[hits].lastIndex。 */
        val currentIndex: Int,
    ) : HighlightHitState

    /** 无命中：查询合法但全章候选区间无一匹配。 */
    object NoHits : HighlightHitState

    /** 上限截断：去重排序后命中数超过 [limit]，只保留前 [acceptedCount] 条，其余计入 [truncatedCount]。 */
    data class Capped(
        /** 保留下来的前若干条命中，已排序。 */
        val hits: List<HighlightHit>,
        /** 命中保留上限，即截断阈值。 */
        val limit: Int,
        /** 当前定位下标，取值 0..[hits].lastIndex。 */
        val currentIndex: Int,
        /** 实际保留条数，与 [hits] 长度一致，恒等于 [limit]。 */
        val acceptedCount: Int,
        /** 被截断丢弃的条数。 */
        val truncatedCount: Int,
    ) : HighlightHitState

    /** 拒绝：查询或区间边界异常，带原因与人读明细，不回退默认命中集合。 */
    data class Rejected(
        /** 失败归类。 */
        val reason: HighlightHitRejectReason,
        /** 人读明细，记录失败时的具体取值，供提示与日志。 */
        val detail: String,
    ) : HighlightHitState
}
