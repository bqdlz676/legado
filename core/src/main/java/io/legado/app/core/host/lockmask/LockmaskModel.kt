package io.legado.app.core.host.lockmask

/**
 * 解锁屏遮罩内存擦除计划契约（纯 JVM，不触碰实际内存与密钥库）。
 * 本包只给出需要清零的缓冲区区块次序，先密文后明文；包间互不 import。
 */

/** 缓冲区区块类别：密文块先擦，明文块后擦。 */
enum class BlockKind {
    CIPHERTEXT,
    PLAINTEXT,
}

/**
 * 待擦除的缓冲区区块（不可变，外部只读）。
 *
 * @property id 区块序号，全计划内唯一。
 * @property kind 密文 / 明文类别。
 * @property bytes 区块字节数，必须为正整数。
 * @property dirty 是否残留敏感数据；同类别内脏块优先擦除。
 */
data class MaskBlock(
    val id: Int,
    val kind: BlockKind,
    val bytes: Int,
    val dirty: Boolean,
)

/** 计划结论原因码：空计划 / 字节非法 / 序号重复 / 无可推进区块。 */
enum class MaskReason {
    /** 计划就绪并可推进。 */
    OK,

    /** 计划为空，无可擦除区块。 */
    EMPTY_PLAN,

    /** 区块字节数非正，结构非法。 */
    BAD_BYTES,

    /** 区块序号重复。 */
    DUPLICATE_ID,

    /** 已擦完仍请求推进。 */
    ADVANCE_EMPTY,
}

/**
 * 擦除计划快照（不可变，外部只读）。
 *
 * @property order 擦除次序：密文块在前、明文块在后。
 * @property nextIndex 下一个待擦区块下标。
 * @property clearedCount 已擦除区块数。
 * @property allCleared 是否已全部擦完。
 * @property reason 最近一次结论原因码。
 */
data class MaskState(
    val order: List<MaskBlock>,
    val nextIndex: Int,
    val clearedCount: Int,
    val allCleared: Boolean,
    val reason: MaskReason,
)

/** 事件封闭集合：下发擦除计划、推进一格、复位。 */
sealed interface LockmaskEvent {
    /** 下发待擦除区块清单，Host 内部重排为擦除次序。 */
    data class PlanReady(val blocks: List<MaskBlock>) : LockmaskEvent

    /** 擦除当前区块并推进到下一格。 */
    data object Advance : LockmaskEvent

    /** 复位到空计划。 */
    data object Reset : LockmaskEvent
}

/** 处置标记：常规通过 / 拒绝 / 降级 / 非法结构。 */
enum class LockmaskMark {
    PLAIN,
    REJECTED,
    DEGRADED,
    INVALID,
}

/** 宿主四态：Ready / Degraded(被拒观察) / Empty(空计划) / Failed(结构非法)。 */
enum class LockmaskStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
