package io.legado.app.core.host.butterflyblank

/**
 * 空白研判用点位：只保留平面坐标，不绑时间戳；本层解决空态与疏密，不做轨迹还原。
 * 为什么不引入时间字段：极密/极疏按空间邻近距离判，混入时间会把停顿误判成密集。
 */
data class BlankPoint(
    val x: Double,
    val y: Double
)

/** 空态类别：空采样、单只、静止、全 NaN、极密、极疏、正常；七类覆盖全部输入情形。 */
enum class BlankStatus {
    EMPTY,
    SINGLE,
    STILL,
    ALL_NAN,
    DENSE,
    SPARSE,
    NORMAL
}

/** 疏密阈值：平均最近邻距离小于等于密阈值判极密，大于等于疏阈值判极疏，之间为正常。 */
object BlankBound {
    const val DENSE_NEIGHBOR = 0.5
    const val SPARSE_NEIGHBOR = 20.0
}

/** 错误码：0 正常；1 空采样；2 部分点位非有限（已按有限子集继续研判）。 */
object BlankCode {
    const val OK = 0
    const val EMPTY = 1
    const val PARTIAL_NAN = 2
}

/** 单帧研判结果：类别、点数、平均最近邻距离与错误码一并回传，字段永不空。 */
data class BlankFrame(
    val frameId: String,
    val pointCount: Int,
    val neighborDistance: Double,
    val status: BlankStatus,
    val errorCode: Int,
    val message: String
)

/** 多帧研判汇总：各类别计数、异常占比与正常帧数；空输入回零值对象。 */
data class BlankTally(
    val counts: Map<BlankStatus, Int>,
    val anomalyRatio: Double,
    val normalCount: Int,
    val errorCode: Int
)

/** 帧内坐标包围盒：有限点的 x/y 上下界，空子集回零矩形，字段非空。 */
data class BoundingBox(
    val xMin: Double,
    val xMax: Double,
    val yMin: Double,
    val yMax: Double
)

/** 严重度顺序表：从正常到异常逐级加重，供选最差异常类别。 */
object BlankSeverity {
    /** 严重度由轻到重排列；下标越大越需要回查采集链路。 */
    val order = listOf(
        BlankStatus.NORMAL,
        BlankStatus.SPARSE,
        BlankStatus.DENSE,
        BlankStatus.SINGLE,
        BlankStatus.STILL,
        BlankStatus.EMPTY,
        BlankStatus.ALL_NAN
    )

    /** 严重度下标：未知类别兜底 0，不抛异常。 */
    fun level(status: BlankStatus): Int = order.indexOf(status).coerceAtLeast(0)
}

/** 空态文案表：类别到中文标签的只读映射，展示层统一从这里取标签。 */
object BlankLabel {
    /** 按类别取中文标签；七类一一对应，展示层不另造别名。 */
    fun of(status: BlankStatus): String = when (status) {
        BlankStatus.EMPTY -> "空采样"
        BlankStatus.SINGLE -> "单只"
        BlankStatus.STILL -> "静止"
        BlankStatus.ALL_NAN -> "全NaN"
        BlankStatus.DENSE -> "极密"
        BlankStatus.SPARSE -> "极疏"
        BlankStatus.NORMAL -> "正常"
    }
}
