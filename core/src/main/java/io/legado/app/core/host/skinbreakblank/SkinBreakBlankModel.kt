package io.legado.app.core.host.skinbreakblank

/**
 * 六种兜底输入模型：空鼓身、零鼓面径、负鼓长、全 NaN、极巨、极微各收口为确定对象。
 * 为什么先兜底再标注：破损输入也要留一条可追溯的安全规格，禁止返回 null 或把异常抛给上层。
 */

/** 破损类别枚举：NONE 为正常路径，UNKNOWN 留给未归类破损，其余六类对应本单六种兜底。 */
enum class BrokenKind(val label: String, val hint: String) {
    NONE("正常", "规格在合法区间内"),
    EMPTY_BODY("空鼓身", "腰径缺损，补参考腰径"),
    ZERO_FACE("零鼓面径", "面径为零，补参考面径"),
    NEGATIVE_LENGTH("负鼓长", "鼓长为负，补参考鼓长"),
    ALL_NAN("参数全 NaN", "四个量全缺，换整套参考规格"),
    OVERSIZED("极巨超限", "数值超上限，钳到工艺上限"),
    UNDERSIZED("极微低于下限", "数值低于下限，钳到工艺下限"),
    UNKNOWN("未归类", "非有限值，钳到安全区间")
}

/** 待兜底规格：直径与长度毫米，绷力牛；字段允许非法值，由宿主收口。 */
data class FallbackSpec(
    val waistMm: Double,
    val faceMm: Double,
    val lengthMm: Double,
    val forceN: Double
) {
    companion object {
        const val MIN_MM = 10.0          // 几何下限 10 毫米，低于此记极微
        const val MAX_MM = 10000.0      // 几何上限 10 米，超此记极巨
        const val MIN_FORCE_N = 0.0
        const val MAX_FORCE_N = 100000.0
        const val DEFAULT_WAIST = 220.0  // 兜底参考腰径
        const val DEFAULT_FACE = 260.0   // 兜底参考面径
        const val DEFAULT_LENGTH = 420.0 // 兜底参考鼓长
        const val DEFAULT_FORCE = 1800.0 // 兜底参考绷力
        val EMPTY = FallbackSpec(Double.NaN, Double.NaN, Double.NaN, Double.NaN)

        /** 参考规格：六种兜底共同的安全基准，保证钳制结果落在同一套工艺区间。 */
        fun reference(): FallbackSpec =
            FallbackSpec(DEFAULT_WAIST, DEFAULT_FACE, DEFAULT_LENGTH, DEFAULT_FORCE)
    }
}

/** 兜底结果：类别、钳制后的安全规格、注记与是否已恢复为可用值。 */
data class FallbackResolution(
    val kind: BrokenKind,
    val waistMm: Double,
    val faceMm: Double,
    val lengthMm: Double,
    val forceN: Double,
    val note: String,
    val recovered: Boolean
) {
    /** 安全规格四元组是否全部有限；兜底对象必须满足，供宿主自检。 */
    fun allFinite(): Boolean =
        waistMm.isFinite() && faceMm.isFinite() && lengthMm.isFinite() && forceN.isFinite()

    /** 类别中文名直取枚举注记，报告展示不另造文案。 */
    fun kindLabel(): String = kind.label
}

/** 兜底校验错误码：保留给未知异常路径，六种已知破损不走本码。 */
enum class BlankErrorCode {
    OK,
    EMPTY_SENTINEL,  // 显式空规格
    UNKNOWN           // 未归类的破损
}

/** 宿主状态四态：Ready 正常规格，Degraded 兜底恢复，Empty 显式空，Failed 带错误码。 */
sealed class BlankState {
    object Empty : BlankState()
    data class Ready(val spec: FallbackSpec, val resolution: FallbackResolution) : BlankState()
    data class Degraded(val resolution: FallbackResolution) : BlankState()
    data class Failed(val code: BlankErrorCode, val reason: String) : BlankState()
}

/** 宿主事件：兜底留痕，无副作用。 */
sealed class BlankEvent {
    object Submitted : BlankEvent()
    data class Resolved(val kind: BrokenKind) : BlankEvent()
    data class Recovered(val kind: BrokenKind) : BlankEvent()
    data class Rejected(val code: BlankErrorCode) : BlankEvent()
}

/** 六类兜底目录：顺序即本单六种输入，供面板与测试逐类对照。 */
object FallbackCatalog {
    /** 六种破损类别，不含正常与未归类。 */
    fun brokenKinds(): List<BrokenKind> = listOf(
        BrokenKind.EMPTY_BODY,
        BrokenKind.ZERO_FACE,
        BrokenKind.NEGATIVE_LENGTH,
        BrokenKind.ALL_NAN,
        BrokenKind.OVERSIZED,
        BrokenKind.UNDERSIZED
    )

    /** 类别中文名直取枚举注记，宿主不自造文案。 */
    fun labelOf(kind: BrokenKind): String = kind.label

    /** 破损类别总数：本单固定六类，供自检核对。 */
    fun size(): Int = brokenKinds().size

    /** 按顺序取破损类别；越界返回 null，由调用方判空。 */
    fun kindAt(index: Int): BrokenKind? = brokenKinds().getOrNull(index)

    /** 六类破损中文名一览，顺序与目录一致。 */
    fun labels(): List<String> = brokenKinds().map { it.label }
}
