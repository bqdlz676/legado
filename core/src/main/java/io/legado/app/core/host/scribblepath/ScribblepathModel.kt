package io.legado.app.core.host.scribblepath

/**
 * 手写涂鸦笔迹路径模型（纯 JVM 纯数据：整数坐标、长整型时间戳，不持有任何 UI / 平台类型；
 * 本包独立声明采样点、判定标记与事件，不引用其他 host 包）。
 *
 * 坐标与时间全部为整数：距离只做平方比较，开方走整数近似，不引入浮点；
 * 时间一律由入参 nowMs 与点内 t 提供，不取系统钟。
 */

/**
 * 一个采样触点。
 *
 * @property x 画布横坐标（整数像素）。
 * @property y 画布纵坐标（整数像素）。
 * @property t 采样时刻，单调不减为佳；负值视为非法输入。
 */
data class PathPoint(
    val x: Int,
    val y: Int,
    val t: Long,
)

/** 路径判定标记：OK 正常；EMPTY 采样点不足两点；DEGRADED 退化现场；INVALID 输入非法。 */
enum class PathMark {

    OK,
    EMPTY,
    DEGRADED,
    INVALID,
}

/**
 * 宿主显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么用 sealed 而非裸布尔：上层翻页与渲染层按状态分流，四态穷尽可查，
 * 不允许用 null 兜底掩盖未覆盖的分支。
 */
sealed interface PathStage {

    /** 现场完整、时间单调、折线有效。 */
    data object Ready : PathStage

    /** 现场可用但有瑕疵：点全部重合、时间倒流或时间戳重复。 */
    data object Degraded : PathStage

    /** 采样点为空或仅有一点，不成折线。 */
    data object Empty : PathStage

    /** 输入被判定非法，报告归零位。 */
    data object Failed : PathStage
}

/**
 * 一次路径分析的只读报告：原始点数、简化后点数、冗余点数、折线总长、笔速峰值与时间单调性。
 *
 * @property pointCount 原始采样点数。
 * @property simplifiedCount 共线冗余剔除后的折点数。
 * @property removedCount 被剔除的共线冗余点数。
 * @property totalLength 折线总长（整数像素近似，各段整数开方后求和）。
 * @property peakSpeed 笔速峰值（像素 / 毫秒，整数近似；无有效时段为 0）。
 * @property monotonicTime 采样时间是否单调不减。
 * @property nowMs 入参时间戳，不取系统钟。
 */
data class PathReport(
    val pointCount: Int,
    val simplifiedCount: Int,
    val removedCount: Int,
    val totalLength: Long,
    val peakSpeed: Long,
    val monotonicTime: Boolean,
    val nowMs: Long,
)

/**
 * 一次分析回执：报告 + 标记 + 可读原因；非法时报告归零位，原因非空。
 *
 * @property report 计算出的路径快照。
 * @property mark 判定标记。
 * @property reason 拦截原因；正常通过为空串。
 */
data class PathOutcome(
    val report: PathReport,
    val mark: PathMark,
    val reason: String,
)

/**
 * 路径状态机输入事件封闭集合。
 *
 * 视觉层只把「采样触点清单 + 时间戳」翻译成这些事件；
 * 简化、求长、测速全部收口在 [ScribblepathHost]，外部不得就地改算法口径。
 */
sealed interface PathEvent {

    /** 喂入一次笔迹采样现场，请求分析；[nowMs] 为入参时间戳，不取系统钟。 */
    data class Inspect(
        val points: List<PathPoint>,
        val nowMs: Long,
    ) : PathEvent

    /** 复位：回到无现场初始态；累计统计不清零。 */
    data object Reset : PathEvent
}
