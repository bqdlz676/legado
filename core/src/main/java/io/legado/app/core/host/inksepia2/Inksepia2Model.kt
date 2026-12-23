package io.legado.app.core.host.inksepia2

/**
 * 乌贼墨纯数据模型（为什么这样做：把墨汁提取率与盐料配比折算成墨色浓度与是否固定的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 乌贼墨规格（不可变，外部只读）。
 *
 * @property extractRatio 墨汁提取率归一值，构造时校验 ∈ [0, 1]（判据①）。
 * @property saltRatio 盐料配比归一值，构造时校验 ∈ [0, 1]（判据②）。
 */
data class SepiaSpec(
    val extractRatio: Float,
    val saltRatio: Float,
) {
    init {
        require(extractRatio in 0f..1f) { "extractRatio 须在 [0,1]（判据①）" }
        require(saltRatio in 0f..1f) { "saltRatio 须在 [0,1]（判据②）" }
    }
}

/**
 * 乌贼墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property density 墨色浓度，按判据③折算并钳到 [0, 1]。
 * @property fixed 经 Fix 后浓度严格大于 0.55 判为已固定（判据④）。
 */
data class SepiaState(
    val spec: SepiaSpec,
    val density: Float,
    val fixed: Boolean,
)

/** 事件封闭集合：乌贼墨发动作，提取 / 盐料 / 固定 / 复位规则收口在 [Inksepia2Host]。 */
sealed class SepiaEvent {

    /** 设墨汁提取率；越界钳到 [0, 1]，连续同参幂等（判据①⑤）。 */
    data class SetExtract(val e: Float) : SepiaEvent()

    /** 设盐料配比；越界钳到 [0, 1]，连续同参幂等（判据②⑤）。 */
    data class SetSalt(val s: Float) : SepiaEvent()

    /** 固定一次；按当前浓度判是否入 Fixed（判据④）。 */
    data object Fix : SepiaEvent()

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : SepiaEvent()
}

/** 本包内收口标记：常规接受 / 越界钳制 / 固定达成 / 同参幂等 / 空态拒入 / 非有限输入进 INVALID。 */
enum class SepiaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 提取率或盐料越界被钳回区间。 */
    CLAMPED,

    /** Fix 后浓度严格大于 0.55，判为已固定。 */
    FIXED,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / 非法下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Thin（初始）/ Thick（已调参或固定未成）/ Fixed（固定达成）/ Reset（已复位）。 */
enum class SepiaStage {
    Thin,
    Thick,
    Fixed,
    Reset,
}
