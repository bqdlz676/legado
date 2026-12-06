package io.legado.app.core.host.inkcinnabar2

/**
 * 朱砂墨纯数据模型（为什么这样做：把汞料配比、油料配比归一后的朱光明艳与封存判定
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型。
 *
 * 消歧说明：本包目录为 `inkcinnabar2`（`2` 后缀系同名消歧约定），与既有 `host/inkcinnabar`
 * 包（纯度 / 研磨时长口径）分属两个包，互不 import；本包领域符号为 `Cinnabar*`。
 *
 * 判据对照（↔ Host 迁移要点）：
 * - ① mercuryRatio ∈ [0, 1]，越界钳回。
 * - ② oilRatio ∈ [0, 1]，越界钳回。
 * - ③ vermilion = min(1, mercuryRatio×0.75 + oilRatio×0.2)，钳到 [0, 1]。
 * - ④ Seal 后 vermilion > 0.5 判 sealed=true（严格大于）。
 * - ⑤ 同参再入幂等，vermilion 不变。
 * - ⑥ 四态 Raw / Ground / Sealed / Reset 穷尽。
 */

/**
 * 朱砂墨规格（不可变，外部只读）。
 *
 * @property mercuryRatio 汞料配比，取值 [0, 1]：汞料越足朱色越沉（判据①）。
 * @property oilRatio 油料配比，取值 [0, 1]：油料辅助墨色光润（判据②）。
 */
data class CinnabarSpec(
    val mercuryRatio: Float,
    val oilRatio: Float,
)

/**
 * 朱砂墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格（钳后取值）；未发事件时为构造基线。
 * @property vermilion 朱光明艳归一值，取值 [0, 1]，由判据③折算。
 * @property sealed 是否封存成功；Seal 后 vermilion > 0.5 置 true（判据④）。
 */
data class CinnabarState(
    val spec: CinnabarSpec,
    val vermilion: Float,
    val sealed: Boolean,
)

/** 事件封闭集合：研磨侧发动作，朱砂规则收口在 [Inkcinnabar2Host]。 */
sealed interface CinnabarEvent {

    /** 设汞料配比；越界钳到 [0, 1]，同汞同油同阶段再入幂等（判据①⑤）。 */
    data class SetMercury(val m: Float) : CinnabarEvent

    /** 设油料配比；越界钳到 [0, 1]，同汞同油同阶段再入幂等（判据②⑤）。 */
    data class SetOil(val o: Float) : CinnabarEvent

    /** 封存：按当前 vermilion 判定 Ground / Sealed（判据④）。 */
    data object Seal : CinnabarEvent

    /** 复位到构造基线；累计统计不清零。 */
    data object Reset : CinnabarEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 封存 / 未封成功 / 同参幂等 / 空态拒入 / 非法输入。 */
enum class CinnabarMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 配比越界被钳回。 */
    CLAMPED,

    /** Seal 后 vermilion 越过封存闸门。 */
    SEALED,

    /** Seal 后 vermilion 未越过闸门，封存未成。 */
    GROUND,

    /** 同汞同油同阶段连入，状态未改。 */
    IDEMPOTENT,

    /** 复位态下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Raw（未研）/ Ground（研成未封）/ Sealed（封存）/ Reset（已复位）。 */
enum class CinnabarStage {
    Raw,
    Ground,
    Sealed,
    Reset,
}
