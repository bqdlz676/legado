package io.legado.app.core.host.polebreakblank

/**
 * 六种兜底模型（polebreakblank）。
 *
 * 口径：空筏身、零竹径、负排长、参数全 NaN、极巨（超上限）、极微（低于下限）
 * 六类异常输入各返回一个确定对象；禁止 null、禁止抛异常，非法值用边界内的默认料形兜底。
 * 本包只做竹筏扎制工艺注记，边界常量在本包内自洽，不跨包依赖形制包。
 */

/** 六类兜底情形；NORMAL 表示输入在边界内，不属于兜底。 */
enum class BlankKind(val label: String, val errorCode: Int) {
    EMPTY_HULL("空筏身", 1),
    ZERO_DIAMETER("零竹径", 2),
    NEGATIVE_LENGTH("负排长", 3),
    ALL_NAN("参数全 NaN", 4),
    OVERSIZED("极巨（超上限）", 5),
    UNDERSIZED("极微（低于下限）", 6),
    NORMAL("正常", 0);

    companion object {
        /** 按错误码反查情形；未知名归 NORMAL。 */
        fun byCode(code: Int): BlankKind = values().firstOrNull { it.errorCode == code } ?: NORMAL
    }
}

/** 原始输入读数；允许携带 NaN 与越界值，由 Host 层判型与兜底。 */
data class PoleBreakBlankInput(
    val lengthM: Double,
    val widthM: Double,
    val diameterCm: Double,
)

/** 单字段回收动作：取默认值、夹到下限、夹到上限、保留原值。 */
enum class RepairAction(val label: String) {
    USE_DEFAULT("取默认料形"),
    CLAMP_MIN("抬到下限"),
    CLAMP_MAX("夹回上限"),
    KEEP("保留原值");
}

/** 单字段修复记录：字段名、原始读数、回收动作、回收后数值。 */
data class FieldRepair(
    val field: String,
    val raw: Double,
    val action: RepairAction,
    val repaired: Double,
)

/**
 * 兜底结果。
 *
 * recovered 表示是否已回收到边界内料形；fallback 三项为兜底后的确定数值，
 * 调用方拿不到 null，也不需要再判 NaN。
 */
data class PoleBreakBlankResult(
    val kind: BlankKind,
    val recovered: Boolean,
    val fallbackLengthM: Double,
    val fallbackWidthM: Double,
    val fallbackDiameterCm: Double,
    val errorCode: Int,
    val message: String,
) {
    companion object {
        // 与形制包一致的合理区间；此处自存一份，保证兜底包可独立编译与测试。
        const val LENGTH_MIN: Double = 0.1
        const val LENGTH_MAX: Double = 100.0
        const val WIDTH_MIN: Double = 0.1
        const val WIDTH_MAX: Double = 30.0
        const val DIAMETER_MIN: Double = 1.0
        const val DIAMETER_MAX: Double = 30.0

        // 默认兜底料形：四米长、一米二宽、六厘米径，是常见两人竹筏的中值规格。
        const val DEFAULT_LENGTH: Double = 4.0
        const val DEFAULT_WIDTH: Double = 1.2
        const val DEFAULT_DIAMETER: Double = 6.0
    }
}
