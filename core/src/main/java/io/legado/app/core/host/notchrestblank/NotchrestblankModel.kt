package io.legado.app.core.host.notchrestblank

/**
 * 卧凹托·六种兜底注记（blank 包）。
 * 空峰形、零峰高、负架长、参数全 NaN、极巨、极微六种输入各返确定对象；
 * 禁止 null、禁止抛异常。适用条件：所有分支都有确定回退值，调用方无需判空。
 */

/** 兜底状态码：0 为入参正常，10–15 对应六种兜底形态。 */
object NotchrestblankCode {
    /** 入参正常：回显原值，不触发兜底。 */
    const val OK = 0

    /** 空峰形：峰数为 0，无峰可架。 */
    const val EMPTY_SHAPE = 10

    /** 零峰高：峰高为 0，笔尖无抬放空间。 */
    const val ZERO_HEIGHT = 11

    /** 负架长：架长为负，尺寸非法。 */
    const val NEG_LENGTH = 12

    /** 参数全 NaN：架长峰高均为 NaN，数值不可用。 */
    const val ALL_NAN = 13

    /** 极巨：尺寸或峰数超上限。 */
    const val HUGE = 14

    /** 极微：尺寸低于下限。 */
    const val TINY = 15
}

/** 兜底默认值与工艺上下限：与形制包口径一致，保证兜底件仍是可成器的常规尺度。 */
object NotchrestblankLimit {
    /** 兜底默认架长：常规桌面笔架幅面。 */
    const val SAFE_LENGTH = 300.0

    /** 兜底默认峰高：常规峰高。 */
    const val SAFE_HEIGHT = 60.0

    /** 兜底默认峰数：五峰常规款。 */
    const val SAFE_COUNT = 5

    /** 架长下限：短于此料小不成器。 */
    const val MIN_LENGTH = 20.0

    /** 架长上限：长于此超出常规幅面。 */
    const val MAX_LENGTH = 2000.0

    /** 峰高下限：低于此无抬笔空间。 */
    const val MIN_HEIGHT = 10.0

    /** 峰高上限：高于此头重脚轻。 */
    const val MAX_HEIGHT = 300.0

    /** 峰数上限：过密槽窄。 */
    const val MAX_COUNT = 32
}

/** 兜底结果：状态码、形态名、兜底后的安全架长/峰高/峰数、说明；字段全部非空。 */
data class NotchrestblankFallback(
    val code: Int,
    val label: String,
    val safeLength: Double,
    val safeHeight: Double,
    val safeCount: Int,
    val message: String,
)

/**
 * 兜底口径纯判断集合：六种形态的识别规则集中一处，Host 只负责组结果。
 */
object NotchrestblankCalc {

    /** 是否参数 NaN：架长或峰高任一为 NaN 即按脏值兜底；峰数为整型不存在 NaN。 */
    fun isAllNaN(length: Double, height: Double): Boolean {
        return length.isNaN() || height.isNaN()
    }

    /** 是否极巨：架长、峰高、峰数任一超上限即判极巨。 */
    fun isHuge(length: Double, height: Double, count: Int): Boolean {
        return length > NotchrestblankLimit.MAX_LENGTH ||
            height > NotchrestblankLimit.MAX_HEIGHT ||
            count > NotchrestblankLimit.MAX_COUNT
    }

    /** 是否极微：架长或峰高低于下限即判极微；峰数下界由空峰形分支先管。 */
    fun isTiny(length: Double, height: Double): Boolean {
        return length < NotchrestblankLimit.MIN_LENGTH ||
            height < NotchrestblankLimit.MIN_HEIGHT
    }

    /** 形态名表：按码回源到中文形态，未知码回退"未分类兜底"。 */
    fun labelOf(code: Int): String = when (code) {
        NotchrestblankCode.OK -> "正常"
        NotchrestblankCode.EMPTY_SHAPE -> "空峰形"
        NotchrestblankCode.ZERO_HEIGHT -> "零峰高"
        NotchrestblankCode.NEG_LENGTH -> "负架长"
        NotchrestblankCode.ALL_NAN -> "参数全 NaN"
        NotchrestblankCode.HUGE -> "极巨"
        NotchrestblankCode.TINY -> "极微"
        else -> "未分类兜底"
    }

    /** 六种兜底状态码表：顺序即工艺注记顺序，供自检六类分支齐备。 */
    fun fallbackCodes(): List<Int> {
        return listOf(
            NotchrestblankCode.EMPTY_SHAPE,
            NotchrestblankCode.ZERO_HEIGHT,
            NotchrestblankCode.NEG_LENGTH,
            NotchrestblankCode.ALL_NAN,
            NotchrestblankCode.HUGE,
            NotchrestblankCode.TINY,
        )
    }

    /** 是否为兜底码：OK 之外的 10–15 都算触发兜底。 */
    fun isFallbackCode(code: Int): Boolean {
        return code != NotchrestblankCode.OK
    }

    /** 安全默认尺度三元组：兜底件统一回到常规五峰款，避免各分支各写一套默认值。 */
    fun safeDefaults(): Triple<Double, Double, Int> {
        return Triple(
            NotchrestblankLimit.SAFE_LENGTH,
            NotchrestblankLimit.SAFE_HEIGHT,
            NotchrestblankLimit.SAFE_COUNT,
        )
    }

    /** 安全值是否落在工艺尺度内：兜底结果自检用，防止补出另一组非法尺寸。 */
    fun safeWithinLimit(length: Double, height: Double, count: Int): Boolean {
        return length in NotchrestblankLimit.MIN_LENGTH..NotchrestblankLimit.MAX_LENGTH &&
            height in NotchrestblankLimit.MIN_HEIGHT..NotchrestblankLimit.MAX_HEIGHT &&
            count in 1..NotchrestblankLimit.MAX_COUNT
    }

    /** 兜底形态种数：六种写死为 6，供自检六类分支是否齐备。 */
    fun fallbackCodeCount(): Int {
        return fallbackCodes().size
    }
}
