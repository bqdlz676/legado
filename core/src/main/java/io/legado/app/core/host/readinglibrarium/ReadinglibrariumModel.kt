package io.legado.app.core.host.readinglibrarium

/**
 * 书橱间（librarium）模型（包 C）。
 *
 * 解决什么：按橱格数与防潮轮次，推算藏书保全度与是否霉变；纯 JVM 纯数据，
 * 不碰文件系统、网络与系统时钟，可离线单测。
 *
 * 口径（对齐派单判据）：
 * - cubbyCount 钳到 [CUBBY_MIN, CUBBY_MAX]，越界计 clamped（判据①）；
 * - dryRounds 钳到 [DRY_MIN, DRY_MAX]，越界计 clamped（判据②）；
 * - preservation = min(1f, cubbyCount / 160f * 0.35f + dryRounds / 14f * 0.65f)，再钳到 [0,1]（判据③）；
 * - dryRounds < [MOULDER_ROUND] 时 mouldering=true，计 mouldering（判据④）；
 * - 同 cubbies+dry 重复设定计 idempotent（判据⑤）；
 * - 四态 Empty / Ready / Degraded(有 clamped 或 mouldering) / Failed（判据⑥）。
 */

/** 橱格数下限。 */
const val CUBBY_MIN: Int = 1

/** 橱格数上限。 */
const val CUBBY_MAX: Int = 160

/** 防潮轮次下限。 */
const val DRY_MIN: Int = 0

/** 防潮轮次上限。 */
const val DRY_MAX: Int = 14

/** 霉变阈值：防潮轮次小于该值即判霉变。 */
const val MOULDER_ROUND: Int = 2

/** 藏书阶段：未设橱格 / 就绪 / 降级 / 失败。 */
enum class LibrariumStage {
    Empty,
    Ready,
    Degraded,
    Failed,
}

/**
 * 书橱规格（钳制后的取值，外部只读）。
 *
 * @property cubbyCount 橱格数。
 * @property dryRounds 防潮轮次。
 */
data class LibrariumSpec(
    val cubbyCount: Int,
    val dryRounds: Int,
)

/**
 * 藏书状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格（钳制后）。
 * @property preservation 保全度，取值 [0,1]。
 * @property mouldering 是否霉变。
 * @property stage 当前阶段。
 */
data class LibrariumState(
    val spec: LibrariumSpec,
    val preservation: Float,
    val mouldering: Boolean,
    val stage: LibrariumStage,
) {

    companion object {
        /** 空快照：橱格占位 1、防潮 0、保全度 0、未霉变、Empty 态。 */
        val Empty: LibrariumState = LibrariumState(
            spec = LibrariumSpec(cubbyCount = CUBBY_MIN, dryRounds = DRY_MIN),
            preservation = 0f,
            mouldering = false,
            stage = LibrariumStage.Empty,
        )
    }
}

/** 藏书事件封闭集合：迁移规则收口在 [LibrariumHost]。 */
sealed interface LibrariumEvent {

    /** 设定橱格数；越界由 Host 钳制。 */
    data class SetCubbies(val cubbies: Int) : LibrariumEvent

    /** 设定防潮轮次；越界由 Host 钳制。 */
    data class SetDry(val rounds: Int) : LibrariumEvent

    /** 回到初始空状态；累计统计不清零。 */
    data object Reset : LibrariumEvent
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class LibrariumMark {
    PLAIN,
    SET_CUBBIES,
    SET_DRY,
    CLAMPED,
    MOULDERING,
    IDEMPOTENT,
    REJECTED,
    FAILED,
}
