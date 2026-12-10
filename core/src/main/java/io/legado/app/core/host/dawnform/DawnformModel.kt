package io.legado.app.core.host.dawnform

/**
 * 一日太阳高度角采样与昼长形态模型（纯数学，不取系统钟、不做 IO、不依赖平台类）。
 *
 * 口径：minute 为自当日 0 时起算的分钟数，合法区间 0..1439；altitude 为太阳高度角，
 * 单位度，地平线上为正、地平线下为负，地平记 0。所有越界与非法值都以错误码回传，不抛异常。
 */

/** 单条高度角采样。 */
data class SolarSample(
    val minute: Int,
    val altitude: Double,
) {
    /** 分钟数是否落在一日合法区间；越界不算崩溃，交给 Host 落成错误码。 */
    fun minuteInRange(): Boolean = minute in 0 until DAY_MINUTES

    /** 高度角必须为有限数；NaN 与 ±∞ 都按非法采样处理，避免污染后续均值与排序。 */
    fun altitudeFinite(): Boolean = altitude.isFinite()

    /** 相对地平的方位：1 地上，0 地平，-1 地下；非有限值归 0 侧，避免符号误判。 */
    fun horizonSide(): Int = when {
        !altitude.isFinite() -> 0
        altitude > 0.0 -> 1
        altitude == 0.0 -> 0
        else -> -1
    }

    /** 采样口语描述：供日志与空态展示，不参与计算。 */
    fun describe(): String = "minute=$minute altitude=$altitude"

    companion object {
        /** 一日总分钟数；上界 1440 本身不属当日，故区间用 0..1439。 */
        const val DAY_MINUTES = 1440
    }
}

/** 结果错误码口径：0 成功，其余为可回查的失败类别；失败也返回确定对象。 */
object FormCode {
    /** 采样合法且形态可计算。 */
    const val OK = 0

    /** 入参采样列表为空，无任何可计算对象。 */
    const val EMPTY = 1

    /** 存在分钟数越界的采样（小于 0 或大于 1439）。 */
    const val BAD_MINUTE = 2

    /** 存在高度角非有限的采样（NaN 或 ±∞）。 */
    const val BAD_ALTITUDE = 3

    /** 错误码转中文提示：上层直接展示，不必再维护一套码表。 */
    fun message(code: Int): String = when (code) {
        OK -> "正常"
        EMPTY -> "采样为空"
        BAD_MINUTE -> "分钟越界"
        BAD_ALTITUDE -> "高度角非有限"
        else -> "未知错误"
    }
}

/**
 * 一日形态结果。所有字段都给确定默认值：无峰值时 peakMinute = -1、peakAltitude = NaN；
 * 无晨昏分界时对应边界 = -1。调用方按 code 判读，全对象不出现 null。
 */
data class FormResult(
    val code: Int,
    val sampleCount: Int,
    val dayLengthMinutes: Int,
    val peakMinute: Int,
    val peakAltitude: Double,
    val dawnMinute: Int,
    val duskMinute: Int,
    val nightMinutes: Int,
    val note: String,
) {
    /** 便捷判读：仅错误码为 OK 时形态字段才可信。 */
    val isOk: Boolean
        get() = code == FormCode.OK

    /** 是否存在有效峰值时刻；-1 表示无峰值。 */
    val hasPeak: Boolean
        get() = peakMinute >= 0

    /** 是否找到晨分界；-1 表示未检出升穿。 */
    val hasDawn: Boolean
        get() = dawnMinute >= 0

    /** 是否找到昏分界；-1 表示未检出降穿。 */
    val hasDusk: Boolean
        get() = duskMinute >= 0

    /** 昼长占一日比例：0..1；无有效结果时回 0，避免除零。 */
    val dayRatio: Double
        get() = if (!isOk || SolarSample.DAY_MINUTES == 0) 0.0
        else dayLengthMinutes.toDouble() / SolarSample.DAY_MINUTES.toDouble()

    /** 满日判据：昼长等于 1440 视为极昼形态。 */
    val isPolarDay: Boolean
        get() = isOk && dayLengthMinutes == SolarSample.DAY_MINUTES

    /** 空日判据：昼长为 0 视为极夜形态。 */
    val isPolarNight: Boolean
        get() = isOk && dayLengthMinutes == 0

    companion object {
        /** 空采样兜底对象：字段全部落默认值，保证上层不必做 null 判断。 */
        fun empty(note: String): FormResult = FormResult(
            code = FormCode.EMPTY,
            sampleCount = 0,
            dayLengthMinutes = 0,
            peakMinute = -1,
            peakAltitude = Double.NaN,
            dawnMinute = -1,
            duskMinute = -1,
            nightMinutes = 0,
            note = note,
        )

        /** 非法入参兜底对象：保留已计数的样本量，形态字段仍取默认值。 */
        fun invalid(code: Int, sampleCount: Int, note: String): FormResult = FormResult(
            code = code,
            sampleCount = sampleCount,
            dayLengthMinutes = 0,
            peakMinute = -1,
            peakAltitude = Double.NaN,
            dawnMinute = -1,
            duskMinute = -1,
            nightMinutes = 0,
            note = note,
        )
    }
}
