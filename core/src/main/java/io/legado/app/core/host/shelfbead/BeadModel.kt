package io.legado.app.core.host.shelfbead

/**
 * 串珠线脚纯数据模型（为什么这样做：把珠距与珠数规格折算成串珠均匀度与已串珠数的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 串珠规格（不可变，外部只读）。
 *
 * @property beadPitch 珠距归一值，构造时校验 ∈ [0, 1]（判据①）。
 * @property beadSize 单串珠数上限，构造时校验 ∈ [1, 12]（判据②）。
 */
data class BeadSpec(
    val beadPitch: Float,
    val beadSize: Int,
) {
    init {
        require(beadPitch in 0f..1f) { "beadPitch 须在 [0,1]（判据①）" }
        require(beadSize in 1..12) { "beadSize 须在 [1,12]（判据②）" }
    }
}

/**
 * 串珠状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property evenly 均匀度，按判据③折算并钳到 [0, 1]。
 * @property beads 当前已串珠数，∈ [0, beadSize]。
 * @property stage 宿主显式状态：Loose / Threaded / Even / Reset（判据⑥）。
 */
data class BeadState(
    val spec: BeadSpec,
    val evenly: Float,
    val beads: Int,
    val stage: BeadStage,
)

/** 事件封闭集合：串珠线脚发动作，珠距 / 珠数 / 穿串 / 复位规则收口在 [ShelfbeadHost]。 */
sealed class BeadEvent {

    /** 设珠距；越界钳到 [0, 1]，连续同参幂等（判据①⑤）。 */
    data class SetPitch(val p: Float) : BeadEvent()

    /** 设单串珠数上限；越界钳到 [1, 12]，连续同参幂等（判据②⑤）。 */
    data class SetSize(val n: Int) : BeadEvent()

    /** 穿串一次：已串珠数 +1 封顶；按当前均匀度判是否入 Even（判据④）。 */
    data object Thread : BeadEvent()

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : BeadEvent()
}

/** 本包内收口标记：常规接受 / 越界钳制 / 均匀达成 / 同参幂等 / 非有限输入进 INVALID。 */
enum class BeadMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 珠距或珠数越界被钳回区间。 */
    CLAMPED,

    /** Thread 后均匀度严格大于 0.62，判为均匀。 */
    EVEN,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Loose（初始未穿）/ Threaded（已穿未均匀）/ Even（均匀达成）/ Reset（已复位）。 */
enum class BeadStage {
    Loose,
    Threaded,
    Even,
    Reset,
}
