package io.legado.app.core.host.shelfpteroma

/**
 * 翼墙（pteroma）模型（包 A）。
 *
 * 解决什么：按翼墙段数与嵌板内缩量，推算侧向稳定度与是否鼓凸；纯 JVM 纯数据，
 * 不碰文件系统、网络与系统时钟，可离线单测。
 *
 * 口径（对齐派单判据）：
 * - wingBays 钳到 [BAYS_MIN, BAYS_MAX]，越界计 clamped（判据①）；
 * - panelInsetMm 钳到 [INSET_MIN_MM, INSET_MAX_MM]，越界计 clamped（判据②）；
 * - stability = min(1f, wingBays / 24f * 0.5f + panelInsetMm / 40f * 0.5f)，再钳到 [0,1]（判据③）；
 * - panelInsetMm < [BULGE_THRESHOLD_MM] 时 bulging=true，计 bulging（判据④）；
 * - 同 bays+inset 重复设定计 idempotent（判据⑤）；
 * - 四态 Empty / Ready / Degraded(有 clamped 或 bulging) / Failed（判据⑥）。
 */

/** 翼墙段数下限。 */
const val BAYS_MIN: Int = 1

/** 翼墙段数上限。 */
const val BAYS_MAX: Int = 24

/** 嵌板内缩下限（毫米）。 */
const val INSET_MIN_MM: Float = 0f

/** 嵌板内缩上限（毫米）。 */
const val INSET_MAX_MM: Float = 40f

/** 鼓凸阈值：内缩小于该值即判鼓凸（毫米）。 */
const val BULGE_THRESHOLD_MM: Float = 4f

/** 翼墙阶段：未设翼墙 / 就绪 / 降级 / 失败。 */
enum class PteromaStage {
    Empty,
    Ready,
    Degraded,
    Failed,
}

/**
 * 翼墙规格（钳制后的取值，外部只读）。
 *
 * @property wingBays 翼墙段数。
 * @property panelInsetMm 嵌板内缩毫米量。
 */
data class PteromaSpec(
    val wingBays: Int,
    val panelInsetMm: Float,
)

/**
 * 翼墙状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格（钳制后）。
 * @property stability 侧向稳定度，取值 [0,1]。
 * @property bulging 是否鼓凸。
 * @property stage 当前阶段。
 */
data class PteromaState(
    val spec: PteromaSpec,
    val stability: Float,
    val bulging: Boolean,
    val stage: PteromaStage,
) {

    companion object {
        /** 空快照：段数占位 1、内缩 0、稳定度 0、未鼓凸、Empty 态。 */
        val Empty: PteromaState = PteromaState(
            spec = PteromaSpec(wingBays = BAYS_MIN, panelInsetMm = INSET_MIN_MM),
            stability = 0f,
            bulging = false,
            stage = PteromaStage.Empty,
        )
    }
}

/** 翼墙事件封闭集合：迁移规则收口在 [PteromaHost]。 */
sealed interface PteromaEvent {

    /** 设定翼墙段数；越界由 Host 钳制。 */
    data class SetBays(val bays: Int) : PteromaEvent

    /** 设定嵌板内缩毫米量；越界由 Host 钳制。 */
    data class SetInset(val inset: Float) : PteromaEvent

    /** 回到初始空状态；累计统计不清零。 */
    data object Reset : PteromaEvent
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class PteromaMark {
    PLAIN,
    SET_BAYS,
    SET_INSET,
    CLAMPED,
    BULGING,
    IDEMPOTENT,
    REJECTED,
    FAILED,
}
