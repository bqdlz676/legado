package io.legado.app.core.host.readprogress

/**
 * 阅读进度与剩余计算状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的标记与状态枚举，不引用 readpos / readrestore 两包（siblingFree）。
 */

/**
 * 分卷计划。
 *
 * @property chapterCount 本卷章数；<=0 视为卷章数缺失。
 * @property pagesPerChapter 每章页数；<=0 视为卷页数缺失（进度以 -1f 占位，不丢卷）。
 */
data class VolumePlan(
    val chapterCount: Int,
    val pagesPerChapter: Int,
)

/**
 * 进度快照。
 *
 * @property percent 总进度，恒 ∈ [0,1]；总页数为 0 时记 0f，绝不记 NaN。
 * @property remainingPages 剩余页数，恒 ≥ 0；越界钳 0。
 * @property perVolume 每卷进度（按卷页数加权）；页数缺失卷以 -1f 占位，卷不丢。
 */
data class ProgressState(
    val percent: Float,
    val remainingPages: Int,
    val perVolume: List<Float>,
)

/** 事件封闭集合：阅读侧发动作，迁移规则收口在 [ReadProgressHost]。 */
sealed interface ProgressEvent {
    /** 给出分卷阅读计划；空清单表示未设计划。 */
    data class SetPlan(val volumes: List<VolumePlan>) : ProgressEvent

    /** 报告当前全局章下标与章内页下标；越界下标钳到合法域。 */
    data class Update(val chapterIndex: Int, val pageInChapter: Int) : ProgressEvent

    /** 数据源报缺 / 报错，携带原因。 */
    data class DataMissing(val reason: String) : ProgressEvent
}

/**
 * 本包内收口标记。
 * [PLAIN] 常规；[CLAMPED] 下标 / 剩余页数越界被钳；[INVALID] 空态更新或非法输入；
 * [MISSING_VOLUME] 本次计算命中缺页数卷（进度以 -1f 占位）。
 */
enum class ProgressMark { PLAIN, CLAMPED, INVALID, MISSING_VOLUME }

/** 宿主四态：Ready / Degraded（有卷缺页数）/ Empty（未设计划或总页数为 0）/ Failed（携带 reason）。 */
enum class ProgressStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
