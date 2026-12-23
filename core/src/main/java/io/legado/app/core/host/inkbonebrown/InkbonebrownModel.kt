package io.legado.app.core.host.inkbonebrown

/**
 * 骨褐（bone brown）状态机模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明自己的规格、快照与状态枚举，不引用其他 host 包）。
 */

/**
 * 骨褐规格：骨炭比与胶浓。
 *
 * @property charRatio 骨炭比（原始入参，未钳制；落定前由宿主钳到 [0, 1]）。
 * @property glueDensity 胶浓（原始入参，未钳制；落定前由宿主钳到 [0, 1]）。
 */
data class BonebrownSpec(
    val charRatio: Float,
    val glueDensity: Float,
)

/**
 * 骨褐快照（不可变，外部只读）。
 *
 * @property spec 最近一次落定的规格；Empty / Failed 态下为哨兵 (0f, 0f)，不做 null 兜底。
 * @property depth 暗褐沉静度 ∈ [0, 1]。
 * @property ashy 是否发灰（胶浓过低，褐气浮散成灰）。
 */
data class BonebrownState(
    val spec: BonebrownSpec,
    val depth: Float,
    val ashy: Boolean,
)

/** 事件封闭集合：视觉侧发动作，骨褐规则收口在 [InkbonebrownHost]。 */
sealed interface BonebrownEvent {
    /** 设定骨炭比。 */
    data class SetChar(val v: Float) : BonebrownEvent

    /** 设定胶浓。 */
    data class SetGlue(val v: Float) : BonebrownEvent

    /** 复位：清空规格，回到 Empty。 */
    data object Reset : BonebrownEvent
}

/** 本包内收口标记。[PLAIN] 直落；[CLAMPED] 越界已钳制；[ASHY] 发灰；[IDLE] 同参幂等；[INVALID] 非法输入。 */
enum class BonebrownVerdict { PLAIN, CLAMPED, ASHY, IDLE, INVALID }

/** 宿主四态：[Ready] 规格完整且无降级；[Degraded] 有钳制或发灰；[Empty] 未设骨炭；[Failed] 输入非法。 */
enum class BonebrownStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
