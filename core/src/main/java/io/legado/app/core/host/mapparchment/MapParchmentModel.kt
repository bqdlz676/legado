package io.legado.app.core.host.mapparchment

/**
 * 绢帛军图 · 羊皮纸地图纯数据模型（东方美学 · 绢帛质感 · 墨色年代分层）。
 *
 * 本包解决的问题：把壳层下发的纸色 / 墨色 / 墨龄 / 暗角与地图缩放归一成纯 JVM
 * 不可变快照；墨龄墨水色回落、暗角与缩放钳制、低缩放藏字规则收口在 Host。不持有
 * UI / 平台类型，独立声明自己的事件、标记与状态枚举，不引用其他 host 包（siblingFree）。
 * 数值口径保守：暗角与缩放都收在省电省内存的窄域内。
 */

/** 墨龄：FRESH 新墨浓黑 / AGED 陈墨褐棕 / FADED 褪墨灰褐。 */
enum class InkAge {
    FRESH,
    AGED,
    FADED,
}

/**
 * 羊皮纸规格（不可变，外部只读）。
 *
 * @property paperArgb 纸色 ARGB（8 位整数）。
 * @property inkArgb 墨水色 ARGB（按墨龄由 Host 收口到规范色）。
 * @property age 墨龄档位。
 * @property vignette 边缘暗角强度，合法域 [0, 0.6]。
 */
data class ParchmentSpec(
    val paperArgb: Int,
    val inkArgb: Int,
    val age: InkAge,
    val vignette: Float,
)

/**
 * 羊皮纸地图快照（不可变）。
 *
 * @property spec 生效羊皮纸规格。
 * @property mapScale 当前地图缩放倍率，合法域 [0.3, 4.0]。
 * @property labelsVisible 地名标注是否可见（低缩放自动隐藏）。
 */
data class ParchmentState(
    val spec: ParchmentSpec,
    val mapScale: Float,
    val labelsVisible: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [MapParchmentHost]。 */
sealed interface ParchmentEvent {
    /** 下发羊皮纸规格。 */
    data class SetSpec(val spec: ParchmentSpec) : ParchmentEvent

    /** 设置地图缩放倍率。 */
    data class SetScale(val scale: Float) : ParchmentEvent

    /** 切换地名标注显隐（低缩放自动隐藏态下不生效）。 */
    data object ToggleLabels : ParchmentEvent

    /** 复位到未初始化态。 */
    data object Reset : ParchmentEvent
}

/** 本包内收口标记：常规接受 / 被拒 / 非法输入 / 越界钳制 / 低缩放藏字 / 切换被忽略。 */
enum class ParchmentMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入（非有限浮点 / 未知墨龄等），状态不变并进 Failed 或计 invalid。 */
    INVALID,

    /** 字段越界被钳在合法域内。 */
    CLAMPED,

    /** 缩放低于阈值，地名标注自动隐藏。 */
    AUTOHIDDEN,

    /** 自动隐藏态下切换标注被忽略。 */
    IGNORED,
}

/** 宿主四态：Ready / Degraded（有 invalid / clamped / autoHidden）/ Empty（未设规格）/ Failed（携带 reason）。 */
enum class ParchmentStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
