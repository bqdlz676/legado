package io.legado.app.core.host.ttssplit

/**
 * 朗读分句模型：纯 JVM 纯数据，不持有 UI / 平台类型；
 * 本包独立声明记录、快照、事件与四态，不引用其他 host 包。
 *
 * 裁决口径：先按句末标点（。！？!；;）切段；超长句再按逗号 / 顿号二次切；
 * 二次切后仍超长的片段按字符上限硬截。每个结果片段都落在上限内。
 */

/** 分句结果片段（不可变，外部只读）。 */
data class SplitChunk(
    val text: String,
    val start: Int,
    val end: Int,
    val mark: ChunkMark,
)

/** 片段处置标记：PLAIN 句内直出；LONG_SPLIT 超长句二次切出；HARD_CUT 硬截；EMPTY 空文本占位。 */
enum class ChunkMark {
    PLAIN,
    LONG_SPLIT,
    HARD_CUT,
    EMPTY,
}

/** 宿主快照（不可变，外部只读）；未载上下文时片段表为空。 */
data class SplitState(
    val chunks: List<SplitChunk>,
    val maxChars: Int,
    val loaded: Boolean,
    val lastEventMs: Long,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [TtssplitHost]。 */
sealed interface SplitEvent {
    /** 载入字符上限；上限必须为正，否则落 Failed。 */
    data class LoadContext(
        val maxChars: Int,
    ) : SplitEvent

    /** 切一次长文；nowMs 由壳层传入，本包不读系统钟。 */
    data class Split(
        val text: String,
        val nowMs: Long,
    ) : SplitEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : SplitEvent
}

/**
 * 宿主显式四态：[Ready] 常规；[Degraded] 发生过二次切分或硬截；[Empty] 未载上下文或空文本；[Failed] 参数非法。
 */
sealed interface SplitStage {

    data object Ready : SplitStage

    data object Degraded : SplitStage

    data object Empty : SplitStage

    data object Failed : SplitStage
}
