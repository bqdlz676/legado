package io.legado.app.core.host.shelfpediment

/**
 * 山花楣（pediment）四态：Ready 收势正常；Degraded 有钳制或压塌；
 * Empty 尚未设楣高；Failed 内部异常预留路径，纯 JVM 输入路径不会发出。
 */
enum class PedimentStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 事件回执标记：OK 正常通过；CLAMPED 楣高或坡度被钳制；
 * CRUSHED 坡度过缓判定压塌；IDEMPOTENT 重复提交同一规格；FAILED 输入非有限值兜底。
 */
enum class PedimentMark {

    OK,
    CLAMPED,
    CRUSHED,
    IDEMPOTENT,
    FAILED,
}

/**
 * 山花楣规格：楣高与坡度。
 *
 * @param tympanumHeightMm 楣高，毫米，有效区间 [50, 900]
 * @param pitchDeg 坡度，度，有效区间 [5, 60]
 */
data class PedimentSpec(
    val tympanumHeightMm: Float,
    val pitchDeg: Int,
)

/**
 * 山花楣只读状态：当前规格、收势度、是否压塌。
 *
 * @param spec 当前规格
 * @param poise 收势度，区间 [0, 1]，越大越稳
 * @param crushed 坡度过缓（小于 10 度）判定为压塌
 */
data class PedimentState(
    val spec: PedimentSpec,
    val poise: Float,
    val crushed: Boolean,
)

/**
 * 山花楣状态机输入事件封闭集合。
 *
 * 视觉层只把楣部操作翻译成这些事件；钳制与压塌规则全部收口在
 * [ShelfpedimentHost]，外部不得就地改快照。
 */
sealed interface PedimentEvent {

    /** 设定楣高（毫米）。 */
    data class SetHeight(
        val v: Float,
    ) : PedimentEvent

    /** 设定坡度（度）。 */
    data class SetPitch(
        val n: Int,
    ) : PedimentEvent

    /** 复位：回到未设楣高的初始态；累计统计不清零。 */
    data object Reset : PedimentEvent
}
