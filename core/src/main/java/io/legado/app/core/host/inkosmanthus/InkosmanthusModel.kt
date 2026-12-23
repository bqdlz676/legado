package io.legado.app.core.host.inkosmanthus

/**
 * 暖金辉光外扩环亮度衰减模型：环序 n 与最大环数，返回每环亮度，超界降级。
 *
 * 适用条件：纯 JVM 纯数据，包间互不 import，类型包内独立声明；不持有平台 / UI 类型，
 * 不读系统时钟，不引入外部随机源。
 */

/**
 * 一次环序查询：ring 为外扩环序号（0 起），maxRings 为最大环数，brightness 为该环亮度。
 */
data class RingQuery(
    val ring: Int,
    val maxRings: Int,
    val brightness: Float,
)

/**
 * 辉光快照：last 为最近一次查询，brightness 为最近一次亮度，history 为保留的查询序列。
 */
data class InkosmanthusState(
    val last: RingQuery?,
    val brightness: Float,
    val history: List<RingQuery>,
)

/**
 * 事件封闭集合：Host 只认这一集合，外部不得就地改状态。
 */
sealed interface InkosmanthusEvent {
    /** 查询某一环亮度。 */
    data class Query(val maxRings: Int, val ring: Int) : InkosmanthusEvent

    /** 复位：清空查询序列；累计统计不清零。 */
    data object Reset : InkosmanthusEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 常规通过；[REJECTED] 环序为负 / 最大环数非法被拒；[DEGRADED] 环序超界走兜底亮度；
 * [CLEARED] 复位清空。
 */
enum class InkosmanthusMark {
    PLAIN,
    REJECTED,
    DEGRADED,
    CLEARED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 曾有 rejected / degraded；[Empty] 未查询；
 * [Failed] 最大环数非法，须复位后恢复。
 */
enum class InkosmanthusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
