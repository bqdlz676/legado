package io.legado.app.core.host.cachequota

/** 待分配额的书（纯值对象，不触碰文件系统）。 */
data class QuotaBook(
    val bookId: String,
    val sizeUnits: Int,
    val weight: Int,
)

/** 配额分配快照（不可变，外部只读）。 */
data class QuotaState(
    val configured: Boolean,
    val totalUnits: Int,
    val floorUnits: Int,
    val allocations: Map<String, Int>,
)

/** 配额事件封闭集合：切分规则收口在 [CachequotaHost]。 */
sealed interface QuotaEvent {

    /** 登记待分配书目与总容量、每书下限；nowMs 口径入参。 */
    data class Register(
        val books: List<QuotaBook>,
        val totalUnits: Int,
        val floorUnits: Int,
        val nowMs: Long,
    ) : QuotaEvent

    /** 分配途中报错；已出分配表保留不回滚。 */
    data class Fail(val reason: String) : QuotaEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : QuotaEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class QuotaMark {
    PLAIN,
    CLAMPED,
    REJECTED,
    INVALID,
    EMPTY,
    FAILED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class QuotaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
