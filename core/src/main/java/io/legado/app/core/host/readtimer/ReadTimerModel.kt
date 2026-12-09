package io.legado.app.core.host.readtimer

/**
 * 阅读计时契约（readtimer）：把一次阅读会话的暂停、切后台、超时上限、负数时长四类边界收口成确定结果。
 * 为什么单包定契约：计时口径（净时长、上限、暂停/后台判定阈值）在一处约束，壳层只按结果取状态与提示。
 * 纯度约束：时刻一律由上层入参 nowMs 注入，本包不读系统钟、不碰 IO、不引协程/日志/随机；同一入参反复计算结论恒定。
 */

/** 计时阈值与上限常量：与状态判定口径一致，Host 不复制字面量。 */
object ReadTimerBounds {
    /** 单会话净阅读上限 120 分钟，超过按上限截断。 */
    const val MAX_SESSION_MS = 120L * 60 * 1000

    /** 切后台判定阈值：后台离开时长超过该值即判后台离开，未超阈值仍按暂停口径处理。 */
    const val BACKGROUND_THRESHOLD_MS = 30_000L
}

/**
 * 一段计时区间：前台净时长、暂停时长、后台时长三段分列。
 * 为什么分段记：暂停与后台离开都不计入净阅读，口径必须在累加前分开，避免空档混入阅读速率。
 */
data class TimerInterval(
    /** 前台处于可阅读状态的时长（毫秒）。 */
    val activeMs: Long,
    /** 主动暂停累计时长（毫秒）。 */
    val pauseMs: Long,
    /** 切后台离开累计时长（毫秒）。 */
    val backgroundMs: Long,
)

/**
 * 计时结果封闭集合：正常态 [Running]；边界态 [Paused] / [Backgrounded] / [OverLimit] / [Invalid]，各带 reason。
 * 为什么用 sealed 而不是字符串标签：状态只有这几种合法取值，收口在编译期，上层不可能拼出第四个状态。
 */
sealed interface TimerResult {
    /** 结果说明：边界态必须写明成因与处置出口，供提示与留痕。 */
    val reason: String

    /** 正常阅读中：净时长在上限内，无暂停、无后台离开。 */
    data class Running(
        /** 净阅读时长（毫秒），原值透传。 */
        val netMs: Long,
        override val reason: String,
    ) : TimerResult

    /** 暂停中：存在暂停时长，阅读未退出但处于挂起，恢复后继续计时。 */
    data class Paused(
        /** 净阅读时长（毫秒）。 */
        val netMs: Long,
        override val reason: String,
    ) : TimerResult

    /** 切后台：后台离开超过阈值，回到前台后续读。 */
    data class Backgrounded(
        /** 净阅读时长（毫秒）。 */
        val netMs: Long,
        override val reason: String,
    ) : TimerResult

    /** 超时上限：净阅读时长超过上限，结果按上限截断，不溢出到下游。 */
    data class OverLimit(
        /** 截断后的净时长（毫秒），恒等于 [ReadTimerBounds.MAX_SESSION_MS]。 */
        val cappedMs: Long,
        override val reason: String,
    ) : TimerResult

    /** 非法时长：存在负时长等无法成算的入参，不产生净时长。 */
    data class Invalid(
        override val reason: String,
    ) : TimerResult
}
