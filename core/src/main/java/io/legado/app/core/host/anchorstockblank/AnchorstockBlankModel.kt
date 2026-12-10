package io.legado.app.core.host.anchorstockblank

/**
 * 空态兜底注记：六种异常输入各自归到一类确定的兜底结果。
 * 适用条件：桅杆空、帆面积零、受风角负、参数全 NaN、极巨超上限、极微低于下限；
 * 任何一类都返回非空记录，字段全部有默认值，不出现 null，也不靠抛异常上报。
 */
enum class AnchorstockBlankKind(val code: Int, val label: String) {
    NORMAL(0, "正常"),
    EMPTY_MAST(1, "空桅杆"),
    ZERO_SAIL(2, "零帆面积"),
    NEGATIVE_ANGLE(3, "负受风角"),
    ALL_NAN(4, "参数全NaN"),
    EXTREME_HIGH(5, "极巨超上限"),
    EXTREME_LOW(6, "极微低于下限");

    companion object {
        /** 按 code 取枚举；未知 code 回退 NORMAL，保证反查永远有确定结果。 */
        fun fromCode(code: Int): AnchorstockBlankKind {
            return values().firstOrNull { it.code == code } ?: NORMAL
        }
    }
}

/**
 * 兜底记录：归一化后的安全取值落在合法区间内，附归类与说明注记。
 * 所有字段都有兜底默认值；构造方不得把任何字段留空。
 */
data class AnchorstockBlankRecord(
    val kind: AnchorstockBlankKind,
    val safeMastHeight: Double,
    val safeSailArea: Double,
    val safeAngleDeg: Double,
    val note: String
) {
    /**
     * 是否属于兜底态：除 NORMAL 外都算异常输入被兜住。
     * 为什么按类别而非数值判定：安全值已收拢进合法区间，单凭数值分不出正常输入与兜底条目。
     */
    val isFallback: Boolean
        get() = kind != AnchorstockBlankKind.NORMAL

    companion object {
        // 合法区间与推算模块保持一致：越界安全值向最近边界收拢。
        const val MAST_MIN = 0.5
        const val MAST_MAX = 60.0
        const val AREA_MIN = 0.0
        const val AREA_MAX = 400.0
        const val ANGLE_MIN = 0.0
        const val ANGLE_MAX = 180.0
    }
}
