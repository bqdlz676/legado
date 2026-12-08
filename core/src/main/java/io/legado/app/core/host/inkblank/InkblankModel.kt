package io.legado.app.core.host.inkblank

/**
 * 墨晕空态纯 JVM 模型（为什么这样做：只收口粒子数 / 强度 / 画布尺寸到兜底文案键与建议键，
 * 不取平台类型；适用条件：纯调度层，本包与其他 host 子包互不 import）。
 */

/** 空态归因：无空态 / 粒子数为 0 / 强度为 0 / 画布过小。 */
enum class InkblankReason {
    /** 三项均正常，无需兜底。 */
    NONE,

    /** 粒子数为 0（判据①）。 */
    ZERO_PARTICLES,

    /** 强度为 0（判据②）。 */
    ZERO_STRENGTH,

    /** 画布面积过小（判据③）。 */
    TINY_CANVAS,
}

/**
 * 空态评估快照（不可变，外部只读）。
 *
 * @property reason 命中的空态归因。
 * @property copyKey 文案键（供壳层 i18n 取值）。
 * @property hintKey 建议键（供壳层给出引导动作）。
 * @property particleCount 评估的粒子数。
 * @property strength 评估的强度。
 * @property canvasArea 画布面积 = width × height。
 */
data class InkblankState(
    val reason: InkblankReason,
    val copyKey: String,
    val hintKey: String,
    val particleCount: Int,
    val strength: Int,
    val canvasArea: Int,
)

/** 事件封闭集合：书案侧发动作，归因优先级与文案键收口在 [InkblankHost]。 */
sealed interface InkblankEvent {

    /** 评估一组渲染参数：粒子数 particleCount、强度 strength、画布宽 width、画布高 height。 */
    data class Assess(
        val particleCount: Int,
        val strength: Int,
        val width: Int,
        val height: Int,
    ) : InkblankEvent

    /** 复位到未评估态；累计统计不清零。 */
    data object Reset : InkblankEvent
}

/** 本包内收口标记：常规接受 / 空态或 Failed 拒入 / 重复幂等。 */
enum class InkblankMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同原始输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready（评估后无空态）/ Degraded（命中兜底文案）/ Empty（未评估）/ Failed（非法输入）。 */
enum class InkblankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
