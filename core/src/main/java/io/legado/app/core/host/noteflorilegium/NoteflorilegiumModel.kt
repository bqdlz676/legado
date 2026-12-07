package io.legado.app.core.host.noteflorilegium

/** 选集生成（florilegium）模型：纯 JVM 纯数据，本包独立声明记录、回执与四态。 */

/** 一条参选摘注；weight 为组内选辑权重，atMs 收录时刻毫秒入参。 */
data class FlorilegiumEntry(
    val id: String,
    val bookId: String,
    val chapterId: String,
    val atMs: Long,
    val text: String,
    val weight: Int,
)

/** 选集中的一条摘注定位；rank 组内名次从 0 起。 */
data class PickedEntry(
    val id: String,
    val groupKey: String,
    val rank: Int,
)

/** 选集只读清单：书 / 章 / 时间三档各自取上限后的结果。 */
data class FlorilegiumSelection(
    val byBook: List<PickedEntry>,
    val byChapter: List<PickedEntry>,
    val byTime: List<PickedEntry>,
)

/** 宿主显式四态：Ready 生成；Degraded 含跳过非法条目；Empty 无源；Failed 非法上限。 */
sealed interface FlorilegiumStage {

    data object Ready : FlorilegiumStage

    data object Degraded : FlorilegiumStage

    data object Empty : FlorilegiumStage

    data object Failed : FlorilegiumStage
}

/** 判定标记：Ok 生成；Capped 发生截断；Invalid 上限非法；EmptySource 无源。 */
enum class FlorilegiumMark {

    Ok,
    Capped,
    Invalid,
    EmptySource,
}

/** 状态机输入事件封闭集合。 */
sealed interface FlorilegiumEvent {

    /** 源摘注就绪，替换内部参选全量。 */
    data class DataReady(
        val entries: List<FlorilegiumEntry>,
    ) : FlorilegiumEvent

    /** 按三档上限生成选集；上限均须 ≥1。 */
    data class Compile(
        val bookCap: Int,
        val chapterCap: Int,
        val timeCap: Int,
    ) : FlorilegiumEvent

    /** 复位：清空参选与选集；累计统计不清零。 */
    data object Reset : FlorilegiumEvent
}
