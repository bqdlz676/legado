package io.legado.app.core.host.readingcryptoporticus2

/**
 * 阅览室地下廊纯数据模型（为什么这样做：把廊间数、灯位亮度归一后的廊内辉光与
 * 巡廊完成判定收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型。
 *
 * 消歧说明：本包目录为 `readingcryptoporticus2`（`2` 后缀系同名消歧约定），与既有
 * `host/readingcryptoporticus` 包分属两个包，互不 import；本包领域符号为 `Cryptoporticus*`。
 *
 * 判据对照（↔ Host 迁移要点）：
 * - ① bayCount ∈ [2, 40]，构造入参越界先钳。
 * - ② lampLevel ∈ [0, 1]，越界钳回。
 * - ③ glow = lampLevel×0.9；Step 后 bays+1 封顶 bayCount。
 * - ④ bays >= bayCount 判 Walked（含等号）。
 * - ⑤ 同 l 再入 Light 辉光不变；满格再 Step 不变。
 * - ⑥ 四态 Dark / Lit / Walked / Sealed 穷尽。
 */

/**
 * 地下廊规格（不可变，外部只读）。
 *
 * @property bayCount 廊间总数，取值 [2, 40]：间数为巡廊完成的上限（判据①）。
 * @property lampLevel 灯位亮度，取值 [0, 1]：0 为熄灯，1 为满亮（判据②）。
 */
data class CryptoporticusSpec(
    val bayCount: Int,
    val lampLevel: Float,
)

/**
 * 地下廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格（钳后取值）；未发事件时为构造基线。
 * @property bays 已巡廊间数，仅 Step 自增并封顶 bayCount（判据③）。
 * @property glow 当前辉光归一值，= lampLevel×0.9（判据③）。
 */
data class CryptoporticusState(
    val spec: CryptoporticusSpec,
    val bays: Int,
    val glow: Float,
)

/** 事件封闭集合：巡廊侧发动作，地下廊规则收口在 [Readingcryptoporticus2Host]。 */
sealed interface CryptoporticusEvent {

    /** 点灯：亮度越界钳到 [0, 1]，同 l 同阶段再入幂等（判据②⑤）。 */
    data class Light(val l: Float) : CryptoporticusEvent

    /** 熄灯：辉光归 0，廊内回到暗态。 */
    data object Darken : CryptoporticusEvent

    /** 巡进一廊：bays+1 封顶 bayCount；满格再入幂等（判据③⑤）。 */
    data object Step : CryptoporticusEvent

    /** 复位到构造基线；累计统计不清零。 */
    data object Reset : CryptoporticusEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 点亮 / 巡廊完成 / 同参幂等 / 空态拒入 / 非法输入。 */
enum class CryptoporticusMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 亮度越界被钳回。 */
    CLAMPED,

    /** 点灯后廊内点亮。 */
    LIT,

    /** 巡廊走完所有廊间。 */
    WALKED,

    /** 同 l 或满格连入，状态未改。 */
    IDEMPOTENT,

    /** 复位态下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Dark（暗）/ Lit（点亮）/ Walked（巡廊完成）/ Sealed（已复位）。 */
enum class CryptoporticusStage {
    Dark,
    Lit,
    Walked,
    Sealed,
}
