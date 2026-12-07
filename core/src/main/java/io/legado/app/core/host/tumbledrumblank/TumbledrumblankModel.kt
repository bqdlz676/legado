package io.legado.app.core.host.tumbledrumblank

/**
 * 玉作—琢磨阶—六种兜底模型。
 * 为什么单独建模：空坯料、零硬度、负尺寸、全 NaN、极巨、极微六类异常输入，
 * 各返回一个字段非空的确定对象；类型与限值集中在本件，Host 只做兜底转换。
 * 适用条件：纯 JVM 层，兜底结果绝不返回 null，绝不抛异常。
 */

/** 坯料合法区间与默认值：越界输入按限值夹紧，NaN 替换为默认值。 */
object TumbledrumblankLimits {
    // 尺寸下限（mm）：低于此值视为极微料
    const val MIN_DIM = 0.1
    // 尺寸上限（mm）：高于此值视为极巨料
    const val MAX_DIM = 1000.0
    // 硬度下限（莫氏）：零或负硬度夹紧到此值
    const val MIN_HARDNESS = 1.0
    // 硬度上限（莫氏）
    const val MAX_HARDNESS = 10.0
    // 兜底默认长/宽/厚（mm）与硬度，供空态与 NaN 态回填
    const val DEFAULT_LENGTH = 30.0
    const val DEFAULT_WIDTH = 20.0
    const val DEFAULT_THICKNESS = 8.0
    const val DEFAULT_HARDNESS = 6.0
}

/** 六类兜底情形：code 稳定，供统计分组与测试逐类核对。 */
enum class TumbledrumBlankKind(val code: Int, val label: String) {
    EMPTY(1, "空坯料"),
    ZERO_HARDNESS(2, "零硬度"),
    NEGATIVE_DIM(3, "负尺寸"),
    ALL_NAN(4, "参数全 NaN"),
    HUGE(5, "极巨超上限"),
    TINY(6, "极微低于下限"),
    VALID(0, "正常");

    companion object {
        /** 按 code 取枚举；未知 code 返回 VALID 兜底。 */
        fun byCode(code: Int): TumbledrumBlankKind = entries.firstOrNull { it.code == code } ?: VALID
    }
}

/**
 * 兜底结果对象。
 * 所有数值字段非空；valid 标记是否为正常输入，fallbackNote 说明触发的兜底原因。
 */
data class TumbledrumblankResult(
    val kind: Int,
    val kindLabel: String,
    val valid: Boolean,
    val fallbackNote: String,
    val lengthMm: Double,
    val widthMm: Double,
    val thicknessMm: Double,
    val hardnessMohs: Double
)
