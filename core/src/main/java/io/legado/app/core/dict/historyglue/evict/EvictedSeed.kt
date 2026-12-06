package io.legado.app.core.dict.historyglue.evict

/**
 * 被汰词保留下来的召回种子：词面、最近时刻、词频随种子带出，另记 [trigger] 供下次召回触发。
 *
 * 〔召回口径〕被汰不等于遗忘：下次打开历史 / 检索近词时，可用 [trigger]（即被汰词面本身）
 * 重新召回该词，避免 LRU 淘汰后用户想找却无痕可溯。
 */
data class EvictedSeed(
    val word: String,
    val lastSeenAt: Long,
    val frequency: Int,
    val trigger: String,
)

/**
 * 淘汰留痕汇总：被汰种子清单 + 空白槽位清单。
 *
 * 〔DUP 说明〕简单名 `Trace` 与 merge / fuzzy 包同名，靠 FQN 隔离，包间互不 import；
 * 详见批单 DUP 节。
 */
data class Trace(
    /** 超容量被汰出的槽位清单（含召回触发词）。 */
    val evicted: List<EvictedSeed>,

    /** 折叠后为空白、未参与排序的槽位清单。 */
    val droppedBlanks: List<BlankSlot>,
)

/** 空白槽位留痕：原始下标 + 原文，供上游核对脏数据。 */
data class BlankSlot(
    val originalIndex: Int,
    val rawWord: String,
)

/**
 * 淘汰结论（sealed 三态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 */
sealed interface EvictOutcome {

    /**
     * 正常汰除态：保留下的槽位序列 + 被汰种子 + 生效容量 + 留痕。
     * 保留次序：最近时刻降序 → 词频降序 → 词面字典序升序；确定性排定。
     */
    data class Kept(
        val kept: List<HistorySlot>,
        val evicted: List<EvictedSeed>,
        val capacity: Int,
        val trace: Trace,
    ) : EvictOutcome

    /**
     * 全汰态：容量上限 ≤ 0 时全部槽位汰出并转召回种子；不崩、不留半套保留表。
     *
     * @param requestedCapacity 入参原始容量（非正），留痕便于上层识别配置异常
     */
    data class Cleared(
        val reason: String,
        val evicted: List<EvictedSeed>,
        val requestedCapacity: Int,
    ) : EvictOutcome

    /**
     * 空历史态：槽位列表为空，或折叠后全部为空白。带原因与空白留痕交上层提示。
     */
    data class Empty(
        val reason: String,
        val droppedBlanks: List<BlankSlot>,
    ) : EvictOutcome
}
