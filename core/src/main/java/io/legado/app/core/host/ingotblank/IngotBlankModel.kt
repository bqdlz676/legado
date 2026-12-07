package io.legado.app.core.host.ingotblank

/**
 * 空态兜底包：空钱径/零厚度/负穿径/全 NaN/极巨/极微六种输入各返回确定对象。
 * 硬约束：结果字段永不返 null，非法输入走兜底值与状态码，Host 层不抛异常、不崩。
 * 适用条件：上游测量值缺失或越界时的第一道滤网；兜底值仅供占位，入库前必须复测。
 */

/** 六种异常类别加正常类：tag 为中文留痕标签，供空态页与统计分项使用。 */
enum class IngotBlankKind(val tag: String) {
    EMPTY_DIAMETER("空钱径"),
    ZERO_THICKNESS("零厚度"),
    NEGATIVE_HOLE("负穿径"),
    ALL_NAN("全 NaN"),
    EXTREME_HUGE("极巨"),
    EXTREME_MICRO("极微"),
    NORMAL("正常"),
}

/** 处置状态：OK 成立；DEGRADED 兜底可复算；REJECTED 拒绝入库，只留痕。 */
enum class IngotBlankStatus(val code: String) {
    OK("B00"),
    DEGRADED("B01"),
    REJECTED("B02"),
}

/** 兜底规格：极巨/极微阈值与缺省安全值集中在此，口径调整只动本对象。 */
data class IngotBlankSpec(
    val hugeThresholdMm: Double = 1.0e6,
    val microThresholdMm: Double = 1.0e-6,
    val saneDiameterMm: Double = 25.0,
    val saneHoleMm: Double = 6.0,
    val saneThicknessMm: Double = 1.5,
)

/** 逐字段有效性标记：三项尺寸各自是否合法，供空态页定位是哪一项缺测。 */
data class IngotBlankFieldFlags(
    val diameterValid: Boolean,
    val holeValid: Boolean,
    val thicknessValid: Boolean,
)

/** 批次审计汇总：六类与三态分项加可复算条数，供整批入库前的质量对照。 */
data class IngotBlankAudit(
    val total: Int,
    val normal: Int,
    val degraded: Int,
    val rejected: Int,
    val recoverable: Int,
)

/** 兜底结果：原值留痕，安全值随行；数值字段全部非空，失败类别也给确定占位。 */
data class IngotBlankResult(
    val rawDiameterMm: Double,
    val rawHoleMm: Double,
    val rawThicknessMm: Double,
    val kind: IngotBlankKind,
    val status: IngotBlankStatus,
    val safeDiameterMm: Double,
    val safeHoleMm: Double,
    val safeThicknessMm: Double,
    val note: String,
)

/** 宿主状态机：Idle 待判；Ready 正常；Degraded 兜底可复算；Failed 拒绝类也持确定结果。 */
sealed class IngotBlankState {
    data object Idle : IngotBlankState()
    data class Ready(val result: IngotBlankResult) : IngotBlankState()
    data class Degraded(val result: IngotBlankResult) : IngotBlankState()
    data class Failed(val result: IngotBlankResult) : IngotBlankState()
}

/** 宿主动作：Assess 判定一次入参；Reset 清空状态回到 Idle。 */
sealed class IngotBlankAction {
    data class Assess(
        val diameterMm: Double,
        val holeMm: Double,
        val thicknessMm: Double,
    ) : IngotBlankAction()
    data object Reset : IngotBlankAction()
}

/** 兜底常量：安全值下限与备注模板，集中一处便于复核。 */
object IngotBlankRules {
    const val MIN_SANE_HOLE_MM: Double = 0.0
}
