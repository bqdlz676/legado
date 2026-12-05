package io.legado.app.core.host.inkvein

/**
 * 墨脉纯数据模型（为什么这样做：把纸张纹理里墨脉走向的枝序、长度与种子收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，三包互不 import）。
 */

/**
 * 一条墨脉（不可变，外部只读）。
 *
 * @property branch 枝序号，从 0 递增，恒小于 density（判据③）。
 * @property length 脉长，归一化到 [0.1, 1]，越界钳回（判据④）。
 * @property seed 生成本条脉所用的种子；同 seed + density 结果幂等（判据⑤）。
 */
data class Vein(
    val branch: Int,
    val length: Float,
    val seed: Int,
)

/**
 * 墨脉状态快照（不可变，外部只读）。
 *
 * @property veins 当前脉序列；未设种子时为空（判据⑥ Empty）。
 * @property seed 生效种子；未设种子为 0。
 */
data class InkveinState(
    val veins: List<Vein>,
    val seed: Int,
)

/** 事件封闭集合：墨脉侧发动作，种子归一 / 密度钳制 / 脉线生成规则收口在 [InkveinHost]。 */
sealed interface InkveinEvent {

    /** 设种子；负值取绝对值计 wrapped，0 按 1 处理计 invalid（判据①）。 */
    data class SetSeed(val seed: Int) : InkveinEvent

    /** 设密度（脉线根数）；钳到 [1, 12]，越界计 clamped（判据②）。 */
    data class SetDensity(val density: Int) : InkveinEvent

    /** 复位到未设种子态；累计统计不清零。 */
    data object Reset : InkveinEvent
}

/** 本包内收口标记：常规接受 / 负种子取绝对值 / 零种子回落 / 越界钳制 / 空态拒入。 */
enum class InkveinMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** seed < 0，取绝对值包裹。 */
    WRAPPED,

    /** seed 为 0，按 1 处理。 */
    INVALID,

    /** density 或 length 越界被钳回。 */
    CLAMPED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 wrapped / invalid / clamped）/ Empty（未设种子）/ Failed。 */
enum class InkveinStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
