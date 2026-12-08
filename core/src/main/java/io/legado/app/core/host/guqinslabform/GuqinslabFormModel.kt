package io.legado.app.core.host.guqinslabform

/**
 * 琴体形制注记：录入琴长、肩宽、面板厚三项实测，推面板面积、槽腹容积、有效弦长。
 * 为什么三件套齐收：缺肩宽算不出面板面积，缺板厚算不出槽腹容积；任一缺项只能走降级或失败分支。
 * 适用条件：纯 JVM 工艺注记，不读系统钟；nowMs 由外层注入，供注记条目落册时刻对照。
 */

/**
 * 琴体规格入参：琴长 / 肩宽单位厘米，面板厚单位毫米。
 * 为什么单位混记毫米：面板厚是木工细尺口径，沿用毫米记实测更准，换算在 Host 内完成。
 */
data class GuqinslabFormSpec(
    val lengthCm: Double,
    val shoulderCm: Double,
    val panelThicknessMm: Double,
    val nowMs: Long
) {

    /** 条目条数口径位：规格恒为单条，空态分支另由 Host 判全缺。 */
    fun size(): Int = 1

    /** 三项是否全部非有限值：全缺才走 Empty，部分缺走 Failed，口径不混；有限性判定与 Host 守门一致，NaN 与 ±∞ 都算非有限。 */
    fun allNonFinite(): Boolean =
        !lengthCm.isFinite() && !shoulderCm.isFinite() && !panelThicknessMm.isFinite()

    /** 规格人读名：注记表条目列示用，不参与推算。 */
    fun displayName(): String = "琴体形制（长 ${lengthCm} / 肩 ${shoulderCm} / 板 ${panelThicknessMm}）"
}

/**
 * 形制推算结果：面板面积平方厘米、槽腹容积立方厘米、有效弦长厘米。
 * 非法入参也返回确定对象：数值项给零作中性兜底，错误码非 0 表示不可用，不借异常上报。
 */
data class GuqinslabFormMeasure(
    val panelAreaCm2: Double,
    val cavityVolumeCm3: Double,
    val effectiveStringLengthCm: Double,
    val errorCode: Int,
    val message: String
) {

    /** 是否推算通过：错误码为 0 才算有效形制。 */
    val isOk: Boolean
        get() = errorCode == 0

    companion object {
        // 琴长合法区间：传世七弦琴通长大致六七十至一百三四十厘米，越此即形制存疑。
        const val LENGTH_MIN: Double = 60.0
        const val LENGTH_MAX: Double = 140.0
        // 肩宽合法区间：琴腰至肩最宽处约十至三十厘米，过窄不成共鸣箱，过宽失琴形。
        const val SHOULDER_MIN: Double = 10.0
        const val SHOULDER_MAX: Double = 30.0
        // 面板厚合法区间：老杉面板约三至十二毫米，过薄易塌，过厚发木。
        const val THICK_MIN: Double = 3.0
        const val THICK_MAX: Double = 12.0
        // 有效弦长系数：岳山至龙龈的有效弦段约占通长七成二，缺徽位实测时按此经验值估算。
        const val STRING_RATIO: Double = 0.72
        // 贴界容差：距任一合法边界不足百分之一即判 Degraded，提示人工复核而不直接作废。
        const val EDGE_TOLERANCE: Double = 0.01

        /** 错误码：三项含非有限值（NaN / 正负无穷）。 */
        const val CODE_NONFINITE: Int = 1001

        /** 错误码：三项出现负值，木工尺寸不可为负。 */
        const val CODE_NEGATIVE: Int = 1002

        /** 错误码：琴长为零，琴体不成形。 */
        const val CODE_ZERO_LENGTH: Int = 1003

        /** 错误码：任一项越出合法区间，形制存疑。 */
        const val CODE_OUT_OF_BOUNDS: Int = 1004

        /** 空结果：全零空表，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: GuqinslabFormMeasure = GuqinslabFormMeasure(0.0, 0.0, 0.0, 0, "空规格")
    }
}

/**
 * 形制四态：Ready 推算通过；Degraded 可算但贴边界需复核；Empty 无规格；Failed 非法入参。
 * 为什么保留 Degraded：贴界琴材并非废品，降级态把「可成琴但需看料」与「彻底不能入册」分开。
 */
sealed class GuqinslabFormState {

    /** 规格合法且不在贴界区，三项推算齐备。 */
    data class Ready(val measure: GuqinslabFormMeasure) : GuqinslabFormState()

    /** 规格可算但贴近合法边界，结果保留，附注复核理由。 */
    data class Degraded(val measure: GuqinslabFormMeasure, val reason: String) : GuqinslabFormState()

    /** 三项全缺，没有可推算对象。 */
    data class Empty(val reason: String) : GuqinslabFormState()

    /** 非法入参：错误码落在 measure.errorCode 同位口径，分支可读码定位问题。 */
    data class Failed(val errorCode: Int, val reason: String) : GuqinslabFormState()
}
