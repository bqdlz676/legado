package io.legado.app.core.host.shelfsoccus

/**
 * 轻履纯数据模型（为什么这样做：把鞋底厚与足弓贴合折算成步履轻捷度与是否打滑的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 轻履规格（不可变，外部只读）。
 *
 * @property soleThicknessMm 鞋底厚（毫米），钳到 [2, 25]（判据①）。
 * @property archFit 足弓贴合度，钳到 [0, 1]（判据②）。
 */
data class SoccusSpec(
    val soleThicknessMm: Float,
    val archFit: Float,
)

/**
 * 轻履状态快照（不可变，外部只读）。
 *
 * @property spec 当前轻履规格；未设鞋底时厚恒 2、贴合恒 0（判据⑥ Empty 口径）。
 * @property nimbleness 步履轻捷归一值，钳到 [0, 1]（判据③）。
 * @property slip 鞋底厚严格小于 4 毫米时判打滑（判据④）。
 */
data class SoccusState(
    val spec: SoccusSpec,
    val nimbleness: Float,
    val slip: Boolean,
)

/** 事件封闭集合：轻履发动作，步履规则收口在 [ShelfsoccusHost]。 */
sealed interface ShelfsoccusEvent {

    /** 设鞋底厚；越界钳到 [2, 25]，连续同厚同贴合幂等（判据①⑤）。 */
    data class SetSole(val v: Float) : ShelfsoccusEvent

    /** 设足弓贴合度；越界钳到 [0, 1]，连续同贴合同厚幂等（判据②⑤）。 */
    data class SetArch(val v: Float) : ShelfsoccusEvent

    /** 复位到未设鞋底态；累计统计不清零。 */
    data object Reset : ShelfsoccusEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 打滑 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfsoccusMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 鞋底厚或贴合度越界被钳回。 */
    CLAMPED,

    /** 鞋底薄落打滑闸门以内，履判打滑。 */
    SLIP,

    /** 连续同厚同贴合，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / slip）/ Empty（未设鞋底）/ Failed。 */
enum class ShelfsoccusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
