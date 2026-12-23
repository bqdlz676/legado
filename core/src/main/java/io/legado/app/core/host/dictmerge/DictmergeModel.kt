package io.legado.app.core.host.dictmerge

/**
 * 多源释义合并层模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的来源条目与合并结果，不引用其他 host 包）。
 *
 * 为什么独立：合并只做去重、按源优先级排序与计数，卡片展示与空态都在别的包。
 */

/**
 * 一条来源释义：来源名、源优先级与释义文本。
 *
 * @property source 来源名，同名释义归入同一源计数。
 * @property rank 源优先级，数值越小优先级越高。
 * @property text 释义原文。
 */
data class SourceSense(
    val source: String,
    val rank: Int,
    val text: String,
)

/**
 * 一次合并的只读结果：去重后释义序列、来源先后、保留 / 剔除条数与分源计数。
 *
 * @property merged 去重后保留的释义文本序列，按源优先级排列。
 * @property order 去重过程中首次出现的来源名先后顺序。
 * @property keptCount 保留条数。
 * @property droppedCount 被去重合并掉的条数。
 * @property sourceCounts 各来源保留条数，键为来源名。
 * @property mark 判定标记。
 */
data class MergeResult(
    val merged: List<String>,
    val order: List<String>,
    val keptCount: Int,
    val droppedCount: Int,
    val sourceCounts: Map<String, Int>,
    val mark: MergeMark,
)

/** 判定标记：OK 合并完成；EMPTY 输入为空；INVALID 来源或优先级非法。 */
enum class MergeMark {

    OK,
    EMPTY,
    INVALID,
}

/**
 * 合并状态机输入事件封闭集合。
 *
 * 视觉层把「多源释义列表 + 调用时刻」翻译成事件；去重与优先级规则全部收口在
 * [DictmergeHost]，外部不得就地改合并序列。
 */
sealed interface MergeEvent {

    /** 合并释义 [senses]；[nowMs] 为调用时刻入参，宿主不读系统时钟。 */
    data class Combine(
        val senses: List<SourceSense>,
        val nowMs: Long,
    ) : MergeEvent

    /** 复位：回到无结果初始态；累计统计不清零。 */
    data object Reset : MergeEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class MergeStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
