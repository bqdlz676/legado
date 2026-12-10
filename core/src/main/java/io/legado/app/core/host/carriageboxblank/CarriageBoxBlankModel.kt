package io.legado.app.core.host.carriageboxblank

/**
 * 空态类别枚举：六种坏输入各占一支，外加一支正常。
 * 为什么类别写死成枚举：兜底路径必须可回源，渲染层按类别选注记版式，不靠猜。
 */
enum class BlankKind(val label: String) {
    EMPTY_WHEELS("空车轮"),
    ZERO_DIAMETER("零轮径"),
    NEG_AXLE("负轴长"),
    ALL_NAN("参数全 NaN"),
    HUGE("极巨"),
    TINY("极微"),
    OK("正常")
}

/**
 * 空态输入注记：四项双精度加车轮数。
 * wheelCount 为整数计数，0 即空车轮；其余量纲与轮制族一致（米 / 吨）。
 */
data class BlankInput(
    val diameter: Double,
    val track: Double,
    val axle: Double,
    val load: Double,
    val wheelCount: Int
)

/**
 * 兜底结果注记：清洗后的确定值、类别与逐条旗标。
 * 禁止 null：每个字段都有兜底默认值；禁止抛异常：Host 内全部分支可回。
 */
data class BlankResult(
    val diameter: Double,
    val track: Double,
    val axle: Double,
    val load: Double,
    val wheelCount: Int,
    val kind: BlankKind,
    val flags: List<String>
) {

    /** 是否施加过任一兜底：旗标非空即兜底过，供上层标注“已校正”。 */
    val fallbackApplied: Boolean
        get() = flags.isNotEmpty()

    /** 清洗后是否全部为有限值：二次自检，杜绝 NaN 漏网到渲染层。 */
    fun allFinite(): Boolean {
        return diameter.isFinite()
            && track.isFinite()
            && axle.isFinite()
            && load.isFinite()
    }

    /** 与另一结果等值比对：同类别同数值同旗标才视为同一兜底结论。 */
    fun sameAs(other: BlankResult): Boolean {
        return kind == other.kind
            && diameter == other.diameter
            && track == other.track
            && axle == other.axle
            && load == other.load
            && wheelCount == other.wheelCount
            && flags == other.flags
    }
}

/** 兜底默认值与阈值：集中一处，调用方与测试共用，禁止散落魔数。 */
object BlankDefaults {
    const val DIAMETER: Double = 0.84
    const val TRACK: Double = 1.435
    const val AXLE: Double = 2.0
    const val LOAD: Double = 0.0
    const val WHEEL_COUNT: Int = 2
    const val HUGE_LIMIT: Double = 1.0e15
    const val TINY_FLOOR: Double = 1.0e-9
}

/** 单字段清洗报告：字段名、原值、清洗后值、触发旗标，供逐格回显。 */
data class BlankFieldReport(
    val field: String,
    val raw: Double,
    val sanitized: Double,
    val touched: Boolean
) {

    /** 该字段是否被改写：原值与清洗值不等即触碰过兜底。 */
    fun wasAdjusted(): Boolean {
        return touched || raw != sanitized
    }
}

/** 字段名常量：清洗报告与旗标共用同一套命名，避免字符串散落。 */
object BlankField {
    const val DIAMETER: String = "diameter"
    const val TRACK: String = "track"
    const val AXLE: String = "axle"
    const val LOAD: String = "load"
    const val WHEELS: String = "wheelCount"
}
