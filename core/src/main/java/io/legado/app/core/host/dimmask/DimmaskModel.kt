package io.legado.app.core.host.dimmask

/**
 * 遮罩不透明度合成纯数据模型（纯 JVM，不碰 WindowManager）。
 *
 * 本包解决的问题：叠加系统亮度与 App 遮罩时，收口合成后的遮罩不透明度，既保留下限
 * 可见度防止过度压暗，又给合成结果设叠加上限；合成公式、保底与上限规则全部封在
 * [DimmaskHost]。独立声明事件、标记与状态枚举，不引用其他 host 包。
 */

/**
 * 遮罩合成快照（不可变，外部只读）。
 *
 * @property sysBrightness 系统屏幕亮度，合法域 [0, 1]。
 * @property maskAlpha App 遮罩不透明度，合法域 [0, 1]。
 * @property combinedAlpha 合成后实际遮罩不透明度，合法域 [0, MAX_MASK]。
 * @property floorKept 是否命中下限保护（合成暗度将跌破最低可见度）。
 * @property capped 是否命中叠加上限（合成暗度超过 MAX_MASK）。
 */
data class MaskState(
    val sysBrightness: Float,
    val maskAlpha: Float,
    val combinedAlpha: Float,
    val floorKept: Boolean,
    val capped: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [DimmaskHost]。 */
sealed interface DimmaskEvent {
    /** 下发系统屏幕亮度，合法域 [0, 1]。 */
    data class SetSystemBrightness(val raw: Float) : DimmaskEvent

    /** 下发 App 遮罩不透明度，合法域 [0, 1]。 */
    data class SetMaskAlpha(val raw: Float) : DimmaskEvent

    /** 复位到未初始化态。 */
    data object Reset : DimmaskEvent
}

/** 本包内收口标记：常规 / 被拒 / 非法 / 越界钳制 / 下限保护 / 叠加上限。 */
enum class DimmaskMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入（非有限浮点等），状态不变并进 Failed。 */
    INVALID,

    /** 亮度或遮罩越界被钳在 [0, 1]。 */
    CLAMPED,

    /** 命中下限保护，可见度未被压穿。 */
    FLOORHOLD,

    /** 命中叠加上限，合成暗度未超过 MAX_MASK。 */
    CAPPED,
}

/** 宿主四态：Ready / Degraded（钳制 / 保底 / 上限）/ Empty（未下发任何值）/ Failed（携带 reason）。 */
enum class DimmaskStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
