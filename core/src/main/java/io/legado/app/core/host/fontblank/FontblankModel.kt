package io.legado.app.core.host.fontblank

/**
 * 字号空态域模型（纯 JVM 整数）。
 * 收口三类空态：字号超界、屏宽过窄、设置损坏；每类给出回退档位与文案键。
 */

/** 宿主四态：Ready 组合正常；Degraded 可回退的越界；Empty 尚未评估；Failed 设置损坏或不变量破坏。 */
enum class FontblankStage { Ready, Degraded, Empty, Failed }

/** 空态原因码。 */
enum class BlankReason {
    /** 尚未评估。 */
    INITIAL,

    /** 组合正常。 */
    READY,

    /** 字号超出上下界。 */
    SIZE_OUT_OF_RANGE,

    /** 屏宽低于最小可用宽度。 */
    WIDTH_TOO_NARROW,

    /** 设置损坏（解析 / 校验失败标志）。 */
    SETTING_CORRUPT,
}

/** 空态常量与文案键单一源。 */
object FontblankSpec {
    const val MIN_SIZE_X10: Int = 100
    const val MAX_SIZE_X10: Int = 320
    const val MIN_WIDTH_PX: Int = 240
    const val DEFAULT_SIZE_X10: Int = 180
    const val DEFAULT_RATIO_X100: Int = 170

    const val KEY_INITIAL: String = "blank.font.initial"
    const val KEY_READY: String = "blank.font.ready"
    const val KEY_SIZE_OUT: String = "blank.font.size_out"
    const val KEY_WIDTH_NARROW: String = "blank.font.width_narrow"
    const val KEY_CORRUPT: String = "blank.font.setting_corrupt"

    /** 字号是否落在合法区间。 */
    fun sizeInRange(sizeX10: Int): Boolean = sizeX10 in MIN_SIZE_X10..MAX_SIZE_X10

    /** 原因码对应文案键。 */
    fun copyKey(reason: BlankReason): String = when (reason) {
        BlankReason.INITIAL -> KEY_INITIAL
        BlankReason.READY -> KEY_READY
        BlankReason.SIZE_OUT_OF_RANGE -> KEY_SIZE_OUT
        BlankReason.WIDTH_TOO_NARROW -> KEY_WIDTH_NARROW
        BlankReason.SETTING_CORRUPT -> KEY_CORRUPT
    }
}

/**
 * 空态快照（不可变，外部只读）。
 * @property reason 原因码。
 * @property copyKey 对应本地化文案键。
 * @property fallbackSizeX10 回退字号 x10。
 * @property fallbackRatioX100 回退行距倍数 x100。
 */
data class FontblankState(
    val reason: BlankReason,
    val copyKey: String,
    val fallbackSizeX10: Int,
    val fallbackRatioX100: Int,
)

/** 事件封闭集合：迁移规则收口在 [FontblankHost]。 */
sealed interface FontblankEvent {
    /**
     * 评估一次设置。
     * @property sizeX10 待评估字号 x10。
     * @property widthPx 待评估屏宽 px。
     * @property corruptFlag 非 0 表示设置损坏。
     */
    data class Evaluate(val sizeX10: Int, val widthPx: Int, val corruptFlag: Int) : FontblankEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : FontblankEvent
}
