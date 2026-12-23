package io.legado.app.core.host.papergrain

/**
 * 宣纸纤维纹理调度纯数据模型（为什么这样做：把缩放倍率 / 纸张种类 / 再生种子收口成
 * 不可变快照，纤维疏密与对比度由 Host 归一后回填；适用条件：纯 JVM 纹理调度层，不持有
 * 任何 UI 或平台类型，三包互不 import）。
 */

/**
 * 纸张规格（归一化之后不可变，外部只读）。
 *
 * @property scale 视图缩放倍率，钳到 [0.5, 3.0]（判据②）。
 * @property fiberDensity 纤维颗粒疏密，随 scale 反向映射到 [0.15, 0.85]（判据③）。
 * @property contrast 纹理对比度，钳到 [0.1, 0.9]（判据④）。
 */
data class GrainSpec(
    val scale: Float,
    val fiberDensity: Float,
    val contrast: Float,
)

/**
 * 宣纸纹理状态快照（不可变，外部只读）。
 *
 * @property spec 归一化之后的规格。
 * @property grainVisible 颗粒是否可见；scale ≥ 2.5 时隐藏，避免放大后颗粒糊屏（判据⑤）。
 * @property seed 再生随机种子；同一种子可复现同一批纤维，种子变更不改疏密档位（Regen）。
 */
data class GrainState(
    val spec: GrainSpec,
    val grainVisible: Boolean,
    val seed: Int,
)

/** 事件封闭集合：纹理调度侧发动作，归一与降级规则收口在 [PaperGrainHost]。 */
sealed interface PaperGrainEvent {

    /** 设缩放倍率；越界钳制，纤维密度按反向映射重算（判据②③⑤）。 */
    data class SetScale(val scale: Float) : PaperGrainEvent

    /** 设纸张种类；仅接受 宣纸 / 绢帛 / 竹简 / 牛皮，其他回落宣纸计 invalid（判据①）。 */
    data class SetPaper(val kind: String) : PaperGrainEvent

    /** 再生纤维：换随机种子，疏密档位与可见性不变。 */
    data class Regen(val seed: Int) : PaperGrainEvent

    /** 复位到未设置态；累计统计不清零。 */
    data object Reset : PaperGrainEvent
}

/** 本包内收口标记：常规接受 / 纸张非法 / 越界钳制 / 密度封顶 / 放大抑制 / 空态拒入。 */
enum class GrainMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 纸张种类非法，回落宣纸。 */
    INVALID,

    /** scale 或对比度越界被钳回。 */
    CLAMPED,

    /** 纤维密度触及上沿 0.85（缩放压到下沿，颗粒最密）。 */
    SATURATED,

    /** scale ≥ 2.5，颗粒被抑制隐藏以免糊屏。 */
    SUPPRESSED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 invalid / clamped / saturated / suppressed）/ Empty（未设置）/ Failed。 */
enum class GrainStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
