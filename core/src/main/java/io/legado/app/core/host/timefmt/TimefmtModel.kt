package io.legado.app.core.host.timefmt

/**
 * 时长文本格式化模型（纯 JVM；本包独立声明输入、结论、分档与处置标记，
 * 不引用其他 host 包）。
 *
 * 全部整数运算：除法取整，余数单独拆出；超过展示上界的时长截断到上限档。
 */

/** 格式化输入契约。 */
data class FmtRule(val totalSeconds: Int)

/** 展示分档：不足 1 分 / 分秒 / 时分 / 截断上限。 */
enum class FmtBand {
    BELOW_MIN,
    MINUTES,
    HOURS,
    CAPPED,
}

/**
 * 格式化结论（不可变，外部只读）。
 *
 * @property totalSeconds 原始秒数。
 * @property hours 拆出的小时数；CAPPED 档恒为 [MAX_HOURS]。
 * @property minutes 拆出的分钟数；CAPPED 档恒为 0。
 * @property seconds 拆出的秒数；时分档与 CAPPED 档恒为 0（上界截断）。
 * @property label 展示文本。
 * @property band 展示分档。
 */
data class FmtOutcome(
    val totalSeconds: Int,
    val hours: Int,
    val minutes: Int,
    val seconds: Int,
    val label: String,
    val band: FmtBand,
)

/**
 * 格式化只读快照。
 *
 * @property outcome 最近一次结论；初始态为全零占位结论。
 * @property nowMs 注入的当前时间戳；不读系统钟。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class FmtState(
    val outcome: FmtOutcome,
    val nowMs: Long,
    val reason: String,
)

/** 处置标记：PLAIN 直出；CAPPED 超上界截断；INVALID 输入非法。 */
enum class FmtMark {
    PLAIN,
    CAPPED,
    INVALID,
}

/** 格式化状态机输入事件封闭集合。 */
sealed interface FmtEvent {

    /** 把一段秒数格式化为展示文本。 */
    data class Format(val rule: FmtRule, val nowMs: Long) : FmtEvent

    /** 复位：回到无格式化初始态；累计统计不清零。 */
    data object Reset : FmtEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class TimefmtStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 展示小时上界：超过即截断为上限档。 */
const val MAX_HOURS: Int = 99

/** 每分钟秒数。 */
const val SECONDS_PER_MINUTE: Int = 60

/** 每小时秒数。 */
const val SECONDS_PER_HOUR: Int = 3600

/** 上界秒数阈值：达到此值即落 CAPPED 档。 */
const val UPPER_BOUND_SECONDS: Int = MAX_HOURS * SECONDS_PER_HOUR
