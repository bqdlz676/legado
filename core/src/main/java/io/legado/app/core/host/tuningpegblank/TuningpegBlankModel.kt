package io.legado.app.core.host.tuningpegblank

/**
 * 空态兜底注记：六种异常输入各自归到一类确定的兜底结果。
 * 为什么六类齐收：空琴体、零琴长、负板厚、全 NaN、极巨、极微各有不同的救回口径，
 * 混在一类里会把「可救回的小疵」与「必须复核的残误」错配到同一种文案。
 * 适用条件：纯 JVM 工艺注记；任何一类都返回非空记录，字段全部有默认值，不出现 null，也不靠抛异常上报。
 */
enum class TuningpegBlankKind(val code: Int, val label: String) {
    NORMAL(0, "正常"),
    EMPTY_BODY(1, "空琴体"),
    ZERO_LENGTH(2, "零琴长"),
    NEGATIVE_THICKNESS(3, "负面板厚"),
    ALL_NAN(4, "参数全NaN"),
    EXTREME_HIGH(5, "极巨超上限"),
    EXTREME_LOW(6, "极微低于下限");

    companion object {
        /** 按 code 取枚举；未知 code 回退 NORMAL，保证反查永远有确定结果。 */
        fun fromCode(code: Int): TuningpegBlankKind {
            return values().firstOrNull { it.code == code } ?: NORMAL
        }
    }
}

/**
 * 兜底记录：归一化后的安全取值落在合法区间内，附归类与说明注记。
 * 所有字段都有兜底默认值；构造方不得把任何字段留空。
 */
data class TuningpegBlankRecord(
    val kind: TuningpegBlankKind,
    val safeLengthCm: Double,
    val safeShoulderCm: Double,
    val safeThicknessMm: Double,
    val note: String
) {

    /** 是否属于兜底态：除 NORMAL 外都算异常输入被兜住。 */
    val isFallback: Boolean
        get() = kind != TuningpegBlankKind.NORMAL

    companion object {
        // 合法区间与形制包保持一致：越界安全值向最近边界收拢。
        const val LENGTH_MIN: Double = 60.0
        const val LENGTH_MAX: Double = 140.0
        const val SHOULDER_MIN: Double = 10.0
        const val SHOULDER_MAX: Double = 30.0
        const val THICK_MIN: Double = 3.0
        const val THICK_MAX: Double = 12.0

        /** 空记录：全零区间内默认值，避免 null 流入展示层。 */
        val Empty: TuningpegBlankRecord = TuningpegBlankRecord(
            TuningpegBlankKind.NORMAL,
            LENGTH_MIN,
            SHOULDER_MIN,
            THICK_MIN,
            "空规格"
        )
    }
}

/**
 * 兜底四态：Ready 正常；Degraded 小疵可救回；Failed 残误需复核；Empty 无条目。
 * 为什么与记录并存：记录负责确定取值，状态负责展示层选版式与告警级别，两层不混写。
 */
sealed class TuningpegBlankState {

    /** 输入在合法区间内，安全值即原值。 */
    data class Ready(val record: TuningpegBlankRecord) : TuningpegBlankState()

    /** 空琴体 / 零琴长 / 负板厚一类，数值已救回，提示人工补料。 */
    data class Degraded(val record: TuningpegBlankRecord, val reason: String) : TuningpegBlankState()

    /** 全 NaN / 极巨 / 极微一类，安全值收拢到边界，需复核后再入册。 */
    data class Failed(val record: TuningpegBlankRecord, val reason: String) : TuningpegBlankState()

    /** 条目序列为空，没有可兜底对象。 */
    data class Empty(val reason: String) : TuningpegBlankState()
}
