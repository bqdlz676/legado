package io.legado.app.core.host.inkcakeform

// 错误码口径：越界一律回传 code，不抛异常；调用方按 code 分支，避免 try-catch 漏接。
// 适用条件：本包只做文房器物注记，不接砚台硬件、不读时钟与网络。
enum class FormErrorCode(val code: Int, val reason: String) {
    OK(0, "入参有效，可参与研磨估算"),
    DIMENSION_INVALID(1, "墨锭长宽厚必须为有限正数且落在尺寸区间内"),
    LAP_INVALID(2, "研磨圈数必须为有限非负数且不超过圈数上限"),
    WATER_INVALID(3, "水量必须为有限非负数且不超过水量上限"),
    NON_FINITE(4, "入参含 NaN 或无穷大，无法参与数值运算"),
    ;

    companion object {
        // 按 code 反查枚举：报表与测试需要把数字码还原成文案，避免两处文案漂移。
        fun byCode(code: Int): FormErrorCode = entries.firstOrNull { it.code == code } ?: OK
    }
}

// 墨锭外形记录：长 / 宽 / 厚单位皆为毫米；厚度决定可磨底面与储墨体量。
// 适用条件：方锭按外接矩形记；圆锭直径同时记入长与宽。
data class CakeShape(
    val lengthMm: Double,
    val widthMm: Double,
    val thicknessMm: Double
)

// 一次研磨动作：laps 为往返圈数；waterMl 为砚面滴入清水毫升数。
data class GrindRecord(
    val laps: Double,
    val waterMl: Double
)

// 出墨注记：concentration 为墨粒占墨液质量比（0 到 1）；
// writableChars 为估算可写字数；evaporationRatio 为水量蒸发损耗占比（0 到 1）。
data class FormMeasure(
    val concentration: Double,
    val writableChars: Double,
    val evaporationRatio: Double
)

// 统一出口：ok 为真时 measure 三个量才可信；ok 为假时 measure 取零值占位，不返 null。
data class FormOutcome(
    val ok: Boolean,
    val code: Int,
    val reason: String,
    val measure: FormMeasure
)

// 经验常量：适用条件为常规松烟 / 油烟墨锭、单次研墨 0.5 到 8 毫升水；
// 超出区间只做注记，不做工艺承诺。
object FormConstants {
    // 墨锭最小可磨尺寸：低于 0.1 毫米视为残锭，不再估算。
    const val MIN_DIM_MM = 0.1
    // 墨锭尺寸上限：超过 500 毫米视为录入错误，而非巨型墨锭。
    const val MAX_DIM_MM = 500.0
    // 圈数下限：未研磨记 0 圈，允许干磨试墨。
    const val MIN_LAP = 0.0
    // 圈数上限：单次研磨超过一万圈视为异常录入。
    const val MAX_LAP = 10000.0
    // 水量下限：零水允许，出墨浓度按干墨口径记。
    const val MIN_WATER_ML = 0.0
    // 水量上限：砚面盛水超过 200 毫升视为录入错误。
    const val MAX_WATER_ML = 200.0
    // 每毫升浓墨可写字数经验基数：按小楷口径，大字另按比例折算。
    const val BASE_WORDS_PER_ML = 120.0
    // 半饱和圈数：圈数边际递减的拐点，30 圈时释放墨量约为上限一半。
    const val HALF_SATURATION_LAP = 30.0
    // 每百圈蒸发占比系数：研磨越久砚面水分散失越多。
    const val EVAPORATION_PER_HUNDRED_LAP = 0.004
    // 清水静置蒸发基线：即使零圈也有少量水汽散失。
    const val BASE_EVAPORATION = 0.01
    // 浓度高位带：大于等于 0.7 记为浓墨带，供统计分档。
    const val HIGH_CONCENTRATION = 0.7
    // 浓度低位带：小于 0.3 记为淡墨带，中间为中墨带。
    const val LOW_CONCENTRATION = 0.3
    // 干墨浓度收口值：零水且有墨量时浓度记此值，避免除零。
    const val DRY_CONCENTRATION = 1.0
}
