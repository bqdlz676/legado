package io.legado.app.core.host.scraperblank

// 六种兜底模块（scraperblank）：对残缺皮张输入返回确定对象，
// 禁止 null、禁止抛异常。六种各有固定归并口径，结果可复现。
// 分层：Model 承载缺陷类型、归并结果与常数；Host 做识别与兜底；Stats 做分布核对。

/** 缺陷类型：六种兜底加上正常态；枚举顺序即识别优先级。 */
enum class BlankCase(
    val code: String,
    val title: String,
    val action: String
) {
    ALL_NAN("B0", "参数全缺", "三项均以史注默认值补齐，按存疑样本留档。"),
    EMPTY_HIDE("B1", "空皮张", "面积归零按残片登记，厚度含水率以默认值兜底。"),
    ZERO_THICKNESS("B2", "零厚度", "厚度取经验下限兜底，防止体积折算除零。"),
    NEG_MOISTURE("B3", "负含水率", "含水率截到经验下限，负值不参与净重折算。"),
    OVERSIZE("B4", "极巨皮张", "面积截到经验上限，按拼幅存疑登记。"),
    UNDERSIZE("B5", "极微皮张", "面积截到经验下限，按残片存疑登记。"),
    NORMAL("B6", "形制正常", "三项均在经验区间内，无需兜底。")
}

/** 原始入参：面积 ㎡、厚度 mm、含水率小数；允许 NaN 与越界，由兜底层归并。 */
data class BlankInput(
    val areaSquareMeter: Double,
    val thicknessMm: Double,
    val moistureRatio: Double
)

/** 兜底结果：原值与归并值并列保留，便于回查；任何字段都不为 null。 */
data class BlankModel(
    val input: BlankInput,
    val case: BlankCase,
    val areaSafe: Double,
    val thickSafe: Double,
    val moistSafe: Double,
    val resolved: Boolean,
    val note: String
) {
    /** 是否属于六种兜底之一；正常态为 false。 */
    val defective: Boolean get() = case != BlankCase.NORMAL

    companion object {
        /** 兜底工厂：打包原值、归并值与固定注记。 */
        fun resolved(
            input: BlankInput,
            case: BlankCase,
            areaSafe: Double,
            thickSafe: Double,
            moistSafe: Double,
            note: String
        ): BlankModel = BlankModel(input, case, areaSafe, thickSafe, moistSafe, true, note)
    }
}

/** 兜底常数：经验边界与默认值与生皮形制模块同口径，避免两套区间漂移。 */
object BlankConstants {
    // 面积经验区间 0.05–12.0 ㎡；下限以下为极微，上限以上为极巨。
    const val AREA_MIN: Double = 0.05
    const val AREA_MAX: Double = 12.0
    // 厚度经验区间 0.3–8.0 mm；零厚度走兜底，不参与体积折算。
    const val THICK_MIN: Double = 0.3
    const val THICK_MAX: Double = 8.0
    // 含水率经验区间 0.20–0.85；负值截到下限。
    const val MOIST_MIN: Double = 0.20
    const val MOIST_MAX: Double = 0.85
    // 缺省兜底值：取各区间中位附近，保证归并结果落在可折算区间内。
    const val AREA_DEFAULT: Double = 2.0
    const val THICK_DEFAULT: Double = 1.5
    const val MOIST_DEFAULT: Double = 0.40
}

/** 纯函数识别与归并工具；Host 与 Stats 共用同一口径。 */
object BlankMath {

    /** 三项是否全部非有限：NaN 或无穷都算缺值。 */
    fun allNaN(input: BlankInput): Boolean =
        !input.areaSquareMeter.isFinite() &&
            !input.thicknessMm.isFinite() &&
            !input.moistureRatio.isFinite()

    /**
     * 识别主缺陷类型。
     * 优先级为什么这样排：全缺先于单项缺值，否则单项 NaN 会被区间判断吞掉；
     * 零值先于越界；面积问题先于厚度、含水率，因为体积由面积起步。
     */
    fun classify(input: BlankInput): BlankCase = when {
        allNaN(input) -> BlankCase.ALL_NAN
        input.areaSquareMeter == 0.0 -> BlankCase.EMPTY_HIDE
        input.thicknessMm == 0.0 -> BlankCase.ZERO_THICKNESS
        input.moistureRatio < 0.0 -> BlankCase.NEG_MOISTURE
        !input.areaSquareMeter.isFinite() -> BlankCase.ALL_NAN
        input.areaSquareMeter > BlankConstants.AREA_MAX -> BlankCase.OVERSIZE
        input.areaSquareMeter < BlankConstants.AREA_MIN -> BlankCase.UNDERSIZE
        else -> BlankCase.NORMAL
    }

    /** 面积归并：非有限取默认；越界夹到上下限；零值取默认并按空皮张登记。 */
    fun safeArea(area: Double): Double {
        if (!area.isFinite()) return BlankConstants.AREA_DEFAULT
        if (area <= 0.0) return BlankConstants.AREA_DEFAULT
        if (area < BlankConstants.AREA_MIN) return BlankConstants.AREA_MIN
        if (area > BlankConstants.AREA_MAX) return BlankConstants.AREA_MAX
        return area
    }

    /** 厚度归并：非有限取默认；零值或越界夹到下限 / 上限。 */
    fun safeThick(thick: Double): Double {
        if (!thick.isFinite()) return BlankConstants.THICK_DEFAULT
        if (thick <= 0.0) return BlankConstants.THICK_MIN
        if (thick < BlankConstants.THICK_MIN) return BlankConstants.THICK_MIN
        if (thick > BlankConstants.THICK_MAX) return BlankConstants.THICK_MAX
        return thick
    }

    /** 含水率归并：非有限取默认；负值截到下限；越上限截到上限。 */
    fun safeMoist(moist: Double): Double {
        if (!moist.isFinite()) return BlankConstants.MOIST_DEFAULT
        if (moist < BlankConstants.MOIST_MIN) return BlankConstants.MOIST_MIN
        if (moist > BlankConstants.MOIST_MAX) return BlankConstants.MOIST_MAX
        return moist
    }

    /** 归并后三项是否都落在可折算区间内：兜底成功的判定口径。 */
    fun isResolvable(area: Double, thick: Double, moist: Double): Boolean =
        area.isFinite() && thick.isFinite() && moist.isFinite() &&
            area >= BlankConstants.AREA_MIN && area <= BlankConstants.AREA_MAX &&
            thick >= BlankConstants.THICK_MIN && thick <= BlankConstants.THICK_MAX &&
            moist >= BlankConstants.MOIST_MIN && moist <= BlankConstants.MOIST_MAX
}
