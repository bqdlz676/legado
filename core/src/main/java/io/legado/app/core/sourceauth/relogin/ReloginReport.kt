package io.legado.app.core.sourceauth.relogin

/**
 * 失败退避档位；纯标签枚举，不散字符串。
 *
 * 为什么分三档：普通档按指数退避继续试；升级档说明连败已成趋势，换长冷却并给上层
 * 升级提示；耗尽档不再自动重试，交人工介入。三档处置路径不同，回执必须分开。
 */
enum class ReloginLevel {

    /** 普通档：连败未达升级阈值，按指数退避封顶后继续。 */
    NORMAL,

    /** 升级档：连败达阈值，固定长冷却并提示用户稍后再试 / 检查凭据。 */
    ESCALATED,

    /** 耗尽档：连败达上限，不再退避，等待人工介入。 */
    EXHAUSTED,
}

/**
 * 单次失败裁决的留痕记录：档位、连败数、退避时长与说明并列。
 *
 * @param level 退避档位，见 [ReloginLevel]
 * @param consecutiveFailures 本次记录后的连续失败次数
 * @param backoffMs 建议退避时长（毫秒）；耗尽档为 0
 * @param note 裁决说明短句（中文，可回源展示）
 * @param decidedAtMs 裁决时刻；由接线层以 nowMs 传入，本件不读系统钟
 */
data class ReloginTrace(
    val level: ReloginLevel,
    val consecutiveFailures: Int,
    val backoffMs: Long,
    val note: String,
    val decidedAtMs: Long,
)

/**
 * 一次失败裁决的封闭回执：是否继续、退避多久、落到哪一档、更新后的状态并列。
 *
 * @param proceed 是否还允许自动重试；耗尽档为 false
 * @param backoffMs 建议退避时长（毫秒）；耗尽档为 0
 * @param level 退避档位
 * @param note 裁决说明短句（中文，可回源展示）
 * @param state 记录本次失败后的更新状态；入参状态不被原地修改
 * @param trace 本次裁决留痕
 * @param decidedAtMs 裁决时刻；由接线层传入
 */
data class ReloginDecision(
    val proceed: Boolean,
    val backoffMs: Long,
    val level: ReloginLevel,
    val note: String,
    val state: ReloginState,
    val trace: ReloginTrace,
    val decidedAtMs: Long,
)
