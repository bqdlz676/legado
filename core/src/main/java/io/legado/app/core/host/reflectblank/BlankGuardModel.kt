package io.legado.app.core.host.reflectblank

/**
 * 空态输入类别。
 * 为什么把六种坏输入分列枚举：每一类的兜底口径不同（补默认 / 钳边界 / 取正），
 * 分开编号便于统计是哪一类空态集中出现，不合并成一个“非法”。
 */
enum class BlankKind(val code: Int, val label: String) {
    OK(0, "正常"),
    EMPTY_SIZE(1, "空尺寸"),
    ZERO_CURVATURE(2, "零曲率"),
    NEGATIVE_THICKNESS(3, "负厚度"),
    ALL_NAN(4, "全 NaN"),
    EXTREME_LARGE(5, "极巨"),
    EXTREME_SMALL(6, "极微");

    /** 是否属于需要兜底恢复的空态：正常样不走回退口径。 */
    fun needsRecovery(): Boolean = this != OK
}

/** 兜底处置动作：标明坏字段是被补默认、钳上限、钳下限还是取正，便于复盘兜底口径。 */
enum class RecoveryAction(val label: String) {
    NONE("未处置"),
    FILL_DEFAULT("补默认值"),
    CLAMP_MAX("钳到上限"),
    CLAMP_MIN("钳到下限"),
    POSITIVE_DEFAULT("取正默认");

    /** 是否属于实际改动了原始值的动作。 */
    fun isApplied(): Boolean = this != NONE
}

/** 空态防护结果模型。
 * 原始值与安全值分开存放：raw 保留现场留痕，safe 是可继续参与几何计算的兜底值。
 */
data class BlankGuardModel(
    val rawDiameter: Double,
    val rawRadius: Double,
    val rawThickness: Double,
    val safeDiameter: Double,
    val safeRadius: Double,
    val safeThickness: Double,
    val kind: BlankKind,
    val action: RecoveryAction,
    val note: String,
    val recovered: Boolean
) {
    /** 安全值是否全部有限：兜底后不得再出现 NaN 或无穷大。 */
    fun safeAllFinite(): Boolean {
        return safeDiameter.isFinite() && safeRadius.isFinite() && safeThickness.isFinite()
    }

    /** 安全厚径比：兜底口径下厚度相对直径的比例，供后续镜形评估复用。 */
    val safeSlenderness: Double
        get() = if (safeDiameter > 0.0) safeThickness / safeDiameter else 0.0

    /** 是否缺值类兜底：补默认与取正属于缺值恢复，钳边界属于越界恢复。 */
    fun isFillRecovery(): Boolean {
        return action == RecoveryAction.FILL_DEFAULT || action == RecoveryAction.POSITIVE_DEFAULT
    }
}

/** 兜底边界与默认值：Host 恢复与测试断言共用同一组口径。 */
object BlankGuardBounds {
    /** 直径默认值：空尺寸时补一个常规小口径。 */
    const val DEFAULT_DIAMETER: Double = 100.0
    /** 曲率半径默认值：零曲率时补一个常规球面半径。 */
    const val DEFAULT_RADIUS: Double = 1000.0
    /** 厚度默认值：负厚度时补一个常规坯厚。 */
    const val DEFAULT_THICKNESS: Double = 8.0

    const val MIN_DIAMETER: Double = 0.5
    const val MAX_DIAMETER: Double = 5000.0
    const val MIN_RADIUS: Double = 1.0
    const val MAX_RADIUS: Double = 10000.0
    const val MIN_THICKNESS: Double = 0.1
    const val MAX_THICKNESS: Double = 200.0

    /** 判断某正数是否低于工艺下限（极微）。 */
    fun belowMin(value: Double, min: Double): Boolean = value > 0.0 && value < min

    /** 判断某数是否超出工程上限（极巨）。 */
    fun aboveMax(value: Double, max: Double): Boolean = value > max
}

/** 模型工厂：按类别组装兜底结果，保证 safe 字段恒为有限正数。 */
object BlankGuardFactory {
    /** 正常样直通：safe 即 raw，标记未恢复。 */
    fun ok(d: Double, r: Double, t: Double): BlankGuardModel {
        return BlankGuardModel(d, r, t, d, r, t, BlankKind.OK, RecoveryAction.NONE, "输入在可用域内", false)
    }

    /** 兜底样：raw 保留现场，safe 用恢复值，动作与备注写明处置口径。 */
    fun recovered(
        rawD: Double,
        rawR: Double,
        rawT: Double,
        safeD: Double,
        safeR: Double,
        safeT: Double,
        kind: BlankKind,
        action: RecoveryAction,
        note: String
    ): BlankGuardModel {
        return BlankGuardModel(rawD, rawR, rawT, safeD, safeR, safeT, kind, action, note, true)
    }
}
