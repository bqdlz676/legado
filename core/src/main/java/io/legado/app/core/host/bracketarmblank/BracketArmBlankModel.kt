package io.legado.app.core.host.bracketarmblank

/** 兜底案例枚举：六种异常输入各对应一个确定案例，另加 NORMAL 直通态。 */
enum class BlankCase(val label: String) {
    EMPTY_ARCH("空牌坊"),
    ZERO_DIAMETER("零柱径"),
    NEGATIVE_HEIGHT("负檐高"),
    ALL_NAN("参数全 NaN"),
    OVERSIZE("极巨超上限"),
    UNDERSIZE("极微低于下限"),
    NORMAL("正常直通")
}

/** 回收动作枚举：标明兜底是回填缺省值、钳到下限、钳到上限还是不动作。 */
enum class RecoveryAction(val label: String) {
    FILL_DEFAULT("回填缺省值"),
    CLAMP_LOWER("钳到下限"),
    CLAMP_UPPER("钳到上限"),
    NONE("直通不动作")
}

/** 兜底常量：合法区间与默认值集中管理，钳制与回填都从这里取数。 */
object BlankDefaults {
    const val MIN_BAYS = 1
    const val MAX_BAYS = 9
    const val MIN_HEIGHT = 0.20
    const val MAX_HEIGHT = 30.0
    const val MIN_DIAMETER = 0.05
    const val MAX_DIAMETER = 2.0
    // 缺省回填值：空牌坊取三间，檐高与柱径取常见石构中值。
    const val DEFAULT_BAYS = 3
    const val DEFAULT_HEIGHT = 3.0
    const val DEFAULT_DIAMETER = 0.30
}

/** 批量兜底的原始入参：与 Host 主入口三项一一对应。 */
data class BlankInput(
    val bays: Int,
    val eaveHeight: Double,
    val columnDiameter: Double
)

/** 边界检查快照：记录三项是否越界，便于排障时回看原始落点。 */
data class BoundaryCheck(
    val baysOutOfRange: Boolean,
    val heightOutOfRange: Boolean,
    val diameterOutOfRange: Boolean,
    val anyOutOfRange: Boolean
)

/**
 * 兜底结果模型：任何异常输入都返回本确定对象，字段永不为 null。
 * recovered 标记是否经过回填或钳制；action 标明回收动作；message 说明原因。
 */
data class BlankFallback(
    val case: BlankCase,
    val action: RecoveryAction,
    val bays: Int,
    val eaveHeight: Double,
    val columnDiameter: Double,
    val recovered: Boolean,
    val message: String
)
