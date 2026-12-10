package io.legado.app.core.host.midnightblank

/**
 * 空态与极端输入兜底模型（纯数学，不取系统钟、不做 IO）。
 *
 * 覆盖六种边界输入：空采样、单点、全天等角、角度全 NaN、极昼、极夜；
 * 另留普通类承接混合采样。每一类都产出确定对象，字段不出现 null，非法值不崩。
 */

/** 兜底采样；minute 仅作峰值时刻参考，altitude 允许 NaN 以模拟全坏输入。 */
data class BlankSample(
    val minute: Int,
    val altitude: Double,
) {
    /** 高度角是否有限；NaN 与 ±∞ 都算非有限，不进均值与极值。 */
    fun finite(): Boolean = altitude.isFinite()

    /** 相对地平方位：1 地上，0 地平或非有限，-1 地下；非有限不归正负任一侧。 */
    fun side(): Int = when {
        !altitude.isFinite() -> 0
        altitude > 0.0 -> 1
        altitude == 0.0 -> 0
        else -> -1
    }

    /** 采样口述描述：供日志展示，不参与分类。 */
    fun describe(): String = "minute=$minute altitude=$altitude"
}

/** 输入形态分类；display 为中文标签，判定只看枚举。 */
enum class BlankCase(val display: String) {
    /** 列表一条采样都没有。 */
    EMPTY("空采样"),

    /** 仅有一条采样，没有前后对比。 */
    SINGLE("单点"),

    /** 多条采样高度角全部相等。 */
    FLAT_ANGLE("全天等角"),

    /** 所有高度角都是 NaN，没有一个有限值。 */
    ALL_NAN("角度全 NaN"),

    /** 所有有限高度角都在地平以上。 */
    POLAR_DAY("极昼"),

    /** 所有有限高度角都在地平及以下。 */
    POLAR_NIGHT("极夜"),

    /** 有限值有正有负、不全相等，属普通一日。 */
    NORMAL("普通"),
    ;

    /** 是否为极地昼夜形态：极昼极夜才参与昼长满空判定。 */
    val isPolar: Boolean
        get() = this == POLAR_DAY || this == POLAR_NIGHT

    companion object {
        /** 按名取形态：未知名回 NORMAL 兜底，分类切换永不落空。 */
        fun byName(name: String): BlankCase =
            values().firstOrNull { it.name == name } ?: NORMAL
    }
}

/** 兜底结果；缺失量用默认值：峰值时刻 -1、峰值与均值 NaN，绝不回 null。 */
data class BlankResult(
    val case: BlankCase,
    val sampleCount: Int,
    val finiteCount: Int,
    val meanAltitude: Double,
    val dayLengthMinutes: Int,
    val peakMinute: Int,
    val peakAltitude: Double,
    val note: String,
) {
    /** 是否存在有限采样；无有限值时均值峰值均为 NaN。 */
    val hasFinite: Boolean
        get() = finiteCount > 0

    /** 是否为空列表形态。 */
    val isEmpty: Boolean
        get() = case == BlankCase.EMPTY

    /** 昼长占一日比例：0..1；无有效结果回 0。 */
    val dayRatio: Double
        get() = if (DAY_MINUTES == 0) 0.0 else dayLengthMinutes.toDouble() / DAY_MINUTES.toDouble()

    /** 均值取有限值；无有限值时回 0，避免界面拿到 NaN 渲染异常。 */
    val meanOrZero: Double
        get() = if (meanAltitude.isNaN()) 0.0 else meanAltitude

    /** 是否极地形态：极昼极夜才按满空日处理。 */
    val isPolar: Boolean
        get() = case.isPolar

    /** 峰值时刻是否有效：-1 即无有效峰值，界面不应渲染峰值标记。 */
    val hasPeak: Boolean
        get() = peakMinute >= 0

    /** 非有限条数快照：总数减有限数，结果内已对账。 */
    val nonFiniteCount: Int
        get() = sampleCount - finiteCount

    /** 昼长是否满日：等于 1440 即极昼形态结果。 */
    val isFullDay: Boolean
        get() = dayLengthMinutes == DAY_MINUTES

    companion object {
        /** 一日总分钟数；极昼记满、极夜记空。 */
        const val DAY_MINUTES = 1440

        /** 全空兜底：计数 0、峰值 -1、均值 NaN、昼长 0，字段齐备。 */
        fun empty(note: String): BlankResult = BlankResult(
            case = BlankCase.EMPTY,
            sampleCount = 0,
            finiteCount = 0,
            meanAltitude = Double.NaN,
            dayLengthMinutes = 0,
            peakMinute = -1,
            peakAltitude = Double.NaN,
            note = note,
        )
    }
}
