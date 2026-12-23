package io.legado.app.core.host.inkboneblack

/**
 * 骨黑墨纯数据模型（为什么这样做：把骨炭量与煅烧时长折算成深邃哑黑与是否返灰的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 骨黑墨规格（不可变，外部只读）。
 *
 * @property boneCharG 骨炭量（g），钳到 [0, 100]（判据①）。
 * @property calcineMinutes 煅烧时长（分钟），钳到 [0, 180]（判据②）。
 */
data class BoneblackSpec(
    val boneCharG: Float,
    val calcineMinutes: Int,
)

/**
 * 骨黑墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前骨黑墨规格；未设骨炭时骨炭恒 0、时长 0（判据⑥ Empty 口径）。
 * @property depth 深邃哑黑归一值，钳到 [0, 1]（判据③）。
 * @property ashen 煅烧时长严格小于 40 分钟时判返灰（判据④）。
 */
data class BoneblackState(
    val spec: BoneblackSpec,
    val depth: Float,
    val ashen: Boolean,
)

/** 事件封闭集合：骨黑墨发动作，墨色规则收口在 [InkboneblackHost]。 */
sealed interface InkboneblackEvent {

    /** 设骨炭量；越界钳到 [0, 100]，连续同骨炭同时长幂等（判据①⑤）。 */
    data class SetChar(val g: Float) : InkboneblackEvent

    /** 设煅烧时长；越界钳到 [0, 180]，连续同时长同骨炭幂等（判据②⑤）。 */
    data class SetMinutes(val m: Int) : InkboneblackEvent

    /** 复位到未设骨炭态；累计统计不清零。 */
    data object Reset : InkboneblackEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 返灰 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkboneblackMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 骨炭量或时长越界被钳回。 */
    CLAMPED,

    /** 时长落在返灰闸门以内，墨色判返灰。 */
    ASHEN,

    /** 连续同骨炭同时长，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / ashen）/ Empty（未设骨炭）/ Failed。 */
enum class InkboneblackStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
