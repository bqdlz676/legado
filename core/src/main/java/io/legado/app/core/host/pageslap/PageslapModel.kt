package io.legado.app.core.host.pageslap

/** 连翻拍击包模型：纯 JVM 纯数据，本包独立声明输入、四态与常量，不引用其他 host 包。 */

/** 触发合并所需的最少连翻次数。 */
const val SLAP_MERGE_MIN_COUNT: Int = 2

/** 合并判定的最大间隔毫秒：间隔不超过此值才并入同一次翻页。 */
const val SLAP_MERGE_INTERVAL_MAX_MS: Long = 250L

/** 节流窗口毫秒：距上一拍在此窗口内仍有剩余节流时间。 */
const val SLAP_THROTTLE_WINDOW_MS: Long = 400L

/** 连翻次数合法上界，超出夹紧。 */
const val SLAP_COUNT_MAX: Int = 100

/**
 * 拍击输入。
 *
 * @property currentPage 当前页序号（非负）。
 * @property consecutiveCount 本次连翻次数；0 落 Empty，负值落 Failed。
 * @property intervalMs 与上一拍的间隔毫秒；负值落 Failed。
 * @property lastEventMs 上一拍时刻毫秒入参；晚于 nowMs 落 Failed。
 */
data class SlapInput(
    val currentPage: Int,
    val consecutiveCount: Int,
    val intervalMs: Long,
    val lastEventMs: Long,
)

/**
 * 宿主显式四态结果：[Ready] 常规合并判定；[Degraded] 次数越界已夹紧；
 * [Empty] 无连翻；[Failed] 页码、间隔或时刻非法。
 */
sealed interface SlapResult {

    /** 输入全部合法：是否合并、合并后目标页、节流剩余毫秒。 */
    data class Ready(
        val currentPage: Int,
        val consecutiveCount: Int,
        val merged: Boolean,
        val mergedTarget: Int,
        val throttleRemainMs: Long,
    ) : SlapResult

    /** 次数越界被夹紧；保留原始次数与夹紧量，目标页按夹紧后次数计算。 */
    data class Degraded(
        val rawCount: Int,
        val consecutiveCount: Int,
        val merged: Boolean,
        val mergedTarget: Int,
        val throttleRemainMs: Long,
        val clampedBy: Int,
    ) : SlapResult

    /** 无连翻：次数为零，携带文案键由壳层展示空态。 */
    data class Empty(
        val reasonKey: String,
    ) : SlapResult

    /** 参数非法：页码负、间隔负、时刻倒退或次数负，携带错误码与文案键。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
    ) : SlapResult
}
