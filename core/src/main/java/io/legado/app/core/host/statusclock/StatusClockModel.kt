package io.legado.app.core.host.statusclock

/**
 * 阅读页顶栏时钟模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径约定：
 * - 时刻一律由入参 minuteOfDay: Int（0–1439）与 nowMs: Long 给出，Host 不取系统时钟；
 * - 全程只用整数运算，不做浮点换算；
 * - 结果走封闭四态 [ClockOutcome]，禁止用 null 兜底空态或失败态。
 */

/** 时钟宿主显式四态：Ready / Degraded / Empty / Failed。 */
sealed interface ClockOutcome {

    /** 常规：分钟落在 [0,1439]，显示文本与刷新口径均可直接消费。 */
    data class Ready(
        val text: String,
        val minuteOfDay: Int,
        val hour24: Boolean,
        val crossDay: Boolean,
        val nextRefreshMs: Long,
    ) : ClockOutcome

    /** 降级：分钟越界但可钳制回 [0,1439] 渲染，note 供回查越界类型。 */
    data class Degraded(
        val text: String,
        val minuteOfDay: Int,
        val hour24: Boolean,
        val crossDay: Boolean,
        val nextRefreshMs: Long,
        val note: String,
    ) : ClockOutcome

    /** 空态：时刻读数缺失，等待系统回填后再显示。 */
    data class Empty(
        val reasonKey: String,
        val suggestion: String,
    ) : ClockOutcome

    /** 失败：入参破坏不可修复的不变量（nowMs 为负）。 */
    data class Failed(
        val errorKey: String,
        val suggestion: String,
    ) : ClockOutcome
}

/** 时钟包内固定常量：一天的分钟数边界与分钟毫秒数。 */
object ClockConst {

    /** 一天最后一分钟的序号：23:59。 */
    const val MAX_MINUTE_OF_DAY: Int = 1439

    /** 一分钟对应的毫秒数。 */
    const val MS_PER_MINUTE: Long = 60_000L
}
