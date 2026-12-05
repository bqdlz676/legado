package io.legado.app.core.host.inkpaletteflow

/**
 * 墨色盘与最近用色流纯数据模型。
 *
 * 本包解决的问题：把选墨、底色亮度、最近用色归一为纯 JVM 状态快照；recent 前置去重 /
 * 逐出、WCAG 对比度提示规则收口在 Host。不持有 UI / 平台类型，独立声明自己的事件、
 * 标记与状态枚举，不引用其他 host 包（siblingFree）。
 */

/** 五档墨色：墨 / 朱 / 金 / 黛蓝 / 赭石。 */
enum class InkTone {
    /** 墨黑。 */
    INK,

    /** 朱红。 */
    CINNABAR,

    /** 泥金。 */
    GOLD,

    /** 黛蓝。 */
    INDIGO,

    /** 赭石。 */
    SEPIA,
}

/**
 * 色盘快照（不可变，外部只读）。
 *
 * @property current 当前墨色。
 * @property recent 最近用色，首位为最新；上限 4，重复前置去重。
 * @property backgroundLuma 底色相对亮度，归一化域 [0, 1]。
 */
data class PaletteState(
    val current: InkTone,
    val recent: List<InkTone>,
    val backgroundLuma: Float,
)

/** 事件封闭集合：色盘侧发动作，迁移规则收口在 [InkPaletteFlowHost]。 */
sealed interface PaletteEvent {
    /** 选墨；传墨色名，解析失败回落 [InkTone.INK] 并计 invalid（判据③）。 */
    data class Pick(val name: String) : PaletteEvent

    /** 设底色相对亮度；越界钳到 [0, 1]。 */
    data class SetBackground(val luma: Float) : PaletteEvent

    /** 复位到未初始化态。 */
    data object Reset : PaletteEvent
}

/** 本包内收口标记：常规接受 / 非法输入 / 逐出尾部 / 低对比提示。 */
enum class PaletteMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 非法输入（墨色名解析失败）。 */
    INVALID,

    /** recent 超上限逐出尾部条目。 */
    EVICTED,

    /** 当前墨色与底色对比度低于阈值（仅提示，不阻断选择）。 */
    LOW_CONTRAST,
}

/** 宿主四态：Ready / Degraded（当前组合低对比）/ Empty（未初始化）/ Failed（携带 reason）。 */
enum class PaletteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
