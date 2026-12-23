package io.legado.app.core.host.timeestimate

/**
 * 全书剩余时长估算模型（纯 JVM 纯数据；本包独立声明规则、结论、分档与置信档，
 * 不引用其他 host 包）。时间戳 nowMs 由调用方注入，不读系统钟。
 */

/**
 * 全书剩余时长估算输入契约。
 *
 * @property remainingWords 剩余未读字数；负值在 Host 侧判 Failed。
 * @property totalWords 全书总字数；负值在 Host 侧判 Failed。
 * @property speedWordsPerMin 当前速度（字 / 分钟，整数）；低于下限判 Failed。
 */
data class EstimateRule(val remainingWords: Int, val totalWords: Int, val speedWordsPerMin: Int)

/** 剩余时长展示单位：分档文本口径。 */
enum class RemainUnit {
    DONE,
    MINUTES,
    HOURS,
}

/** 置信档：剩余字数样本与速度共同决定。 */
enum class Confidence {
    HIGH,
    MEDIUM,
    LOW,
}

/**
 * 剩余时长结论（不可变，外部只读）。
 *
 * @property remainingWords 剩余未读字数。
 * @property remainingSeconds 预计剩余秒数。
 * @property label 分档文本：不足 1 分 / 分秒 / 时分 / 已读完。
 * @property unit 展示单位档。
 * @property confidence 置信档。
 */
data class EstimateOutcome(
    val remainingWords: Int,
    val remainingSeconds: Int,
    val label: String,
    val unit: RemainUnit,
    val confidence: Confidence,
)

/**
 * 估算只读快照。
 *
 * @property outcome 最近一次结论；初始态为全零占位结论。
 * @property nowMs 注入的当前时间戳；不读系统钟。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class EstimateState(
    val outcome: EstimateOutcome,
    val nowMs: Long,
    val reason: String,
)

/** 处置标记：PLAIN 直出；LOOSE 速度过慢、估计偏粗；INVALID 输入非法。 */
enum class EstimateMark {
    PLAIN,
    LOOSE,
    INVALID,
}

/** 估算状态机输入事件封闭集合。 */
sealed interface EstimateEvent {

    /** 按剩余字数、总字数与速度估算全书剩余时长。 */
    data class Estimate(val rule: EstimateRule, val nowMs: Long) : EstimateEvent

    /** 复位：回到无估算初始态；累计统计不清零。 */
    data object Reset : EstimateEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class EstimateStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 速度下限（字 / 分钟）；低于此值按非法处理。 */
const val MIN_SPEED: Int = 1

/** 低速阈值：速度不超过此值落 Degraded，置信记 LOW。 */
const val LOW_SPEED: Int = 30

/** 稳速阈值：速度达到此值且样本充足时置信记 HIGH。 */
const val STEADY_SPEED: Int = 100

/** 充足样本字数：剩余字数低于此值时置信不记 HIGH。 */
const val SMALL_SAMPLE: Int = 500
