package io.legado.app.core.host.notezibaldone

/** 杂记本（zibaldone）归档模型：纯 JVM 纯数据，本包独立声明记录、回执与四态。 */

/** 一叠杂记：主题 + 关键字清单；摘注按关键字命中计分归入。 */
data class PileSpec(
    val id: String,
    val topic: String,
    val keywords: List<String>,
)

/** 一条待归档摘注；atMs 为摘录时刻（毫秒，调用方注入，Host 不取系统钟）。 */
data class BaldoneNote(
    val id: String,
    val text: String,
    val atMs: Long,
)

/** 归档回执：落叠结果；tieResolved 表示是否经平手兜底裁决。 */
data class PileAssignment(
    val pileId: String,
    val score: Int,
    val tieResolved: Boolean,
)

/** 归档只读快照：叠册表、最近落叠结果、显式四态。 */
data class BaldoneState(
    val piles: List<PileSpec>,
    val assignment: PileAssignment,
    val stage: BaldoneStage,
)

/** 宿主显式四态：Ready 归档；Degraded 零命中兜底；Empty 无源；Failed 非法。 */
sealed interface BaldoneStage {

    data object Ready : BaldoneStage

    data object Degraded : BaldoneStage

    data object Empty : BaldoneStage

    data object Failed : BaldoneStage
}

/** 判定标记：Ok 命中；Tie 平分兜底；ZeroHit 零命中；Invalid 非法；EmptySource 无源。 */
enum class BaldoneMark {

    Ok,
    Tie,
    ZeroHit,
    Invalid,
    EmptySource,
}

/** 状态机输入事件封闭集合；计分与兜底规则收口在 Host。 */
sealed interface BaldoneEvent {

    /** 源叠册就绪，替换内部全量叠册表。 */
    data class DataReady(
        val piles: List<PileSpec>,
    ) : BaldoneEvent

    /** 投递一条摘注，算出应落哪一叠。 */
    data class Classify(
        val note: BaldoneNote,
    ) : BaldoneEvent

    /** 登记某叠最近被使用时刻，只影响后续平手裁决。 */
    data class Touch(
        val pileId: String,
        val atMs: Long,
    ) : BaldoneEvent

    /** 复位：清空叠册与归档；累计统计不清零。 */
    data object Reset : BaldoneEvent
}
