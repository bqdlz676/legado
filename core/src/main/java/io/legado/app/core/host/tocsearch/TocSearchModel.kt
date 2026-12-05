package io.legado.app.core.host.tocsearch

/**
 * 目录搜索状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明自己的条目、快照、事件、标记与三态枚举，不引用另外两个宿主包。
 *
 * 注意：本包 [TocRow] 与 `core.index.TocFlattener.TocRow` 仅简单名相同，
 * 字段集合与职责均不同，两包互不 import。
 */

/**
 * 目录单条条目（不可变）。
 *
 * @property index 条目在目录中的 0 起始位次，命中列表按它升序。
 * @property title 章节标题原文；匹配时 trim + 大小写不敏感包含。
 */
data class TocRow(
    val index: Int,
    val title: String,
)

/**
 * 目录搜索快照（不可变，外部只读）。
 *
 * @property rows 全量目录条目；DataReady 下发。
 * @property keyword 当前生效关键词（已 trim）；空串表示未过滤。
 * @property matched 命中条目的 index 升序列表。
 * @property cursor 当前命中位在 [matched] 中的下标；无命中为 -1。
 */
data class TocSearchState(
    val rows: List<TocRow>,
    val keyword: String,
    val matched: List<Int>,
    val cursor: Int,
)

/** 目录搜索链封闭事件集合：视觉侧发动作，收口规则落在 [TocSearchHost]。 */
sealed interface TocSearchEvent {

    /** 下发一批目录条目；保留当前关键词重新过滤。 */
    data class DataReady(val rows: List<TocRow>) : TocSearchEvent

    /** 提交关键词；trim + 大小写不敏感包含匹配，空关键词清空命中。 */
    data class Search(val kw: String) : TocSearchEvent

    /** 跳到下一命中；到末尾回绕到 0 计 wrapped。 */
    data object Next : TocSearchEvent

    /** 跳到上一命中；到 0 回绕到末尾计 wrapped。 */
    data object Prev : TocSearchEvent

    /** 清空关键词与命中，目录条目保留。 */
    data object Clear : TocSearchEvent

    /** 回到初始空快照；累计统计保留不清零。 */
    data object Reset : TocSearchEvent
}

/**
 * 本包内收口标记。
 * [PLAIN] 常规更新；
 * [WRAPPED] 游标在命中环上回绕；
 * [REJECTED] 无命中时 Next / Prev 被拒。
 */
enum class TocSearchMark {
    PLAIN,
    WRAPPED,
    REJECTED,
}

/** 宿主三态：[Ready] 就绪；[Degraded] 出现过回绕；[Empty] 无目录；[Failed] 预留对称位。 */
enum class TocSearchStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
