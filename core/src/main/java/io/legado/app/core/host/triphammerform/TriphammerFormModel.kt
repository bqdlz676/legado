package io.legado.app.core.host.triphammerform

// 本包口径：水碓舂捣工艺注记（水碓—抬锤阶—舂捣率），绕开水磨、砻谷、药碾、辘轳四套工艺。
// Model 只承载规格、状态与错误码，不做计算；计算归 Host，快照归 Stats。

/** 物理常量：重力加速度 m/s²。取标准重力 9.81，工艺估算不随地点修正。 */
const val TRIPHAMMER_FORM_GRAVITY = 9.81

/** 水轮半径下限（米）：小于此值视为碓身不成形，拒绝入算。 */
const val TRIPHAMMER_FORM_RADIUS_MIN = 0.05

/** 水轮半径上限（米）：传统水碓轮径不会超过 5 米，超此值判越界。 */
const val TRIPHAMMER_FORM_RADIUS_MAX = 5.0

/** 碓杆长下限（米）：杆短于 0.1 米无法构成杠杆抬锤。 */
const val TRIPHAMMER_FORM_LEVER_MIN = 0.1

/** 碓杆长上限（米）：杆长 8 米为结构刚度上限，超此值判越界。 */
const val TRIPHAMMER_FORM_LEVER_MAX = 8.0

/** 碓头重下限（千克）：轻于 0.5 千克冲不起土层，不算碓头。 */
const val TRIPHAMMER_FORM_WEIGHT_MIN = 0.5

/** 碓头重上限（千克）：500 千克为人力木杆碓的承重上限。 */
const val TRIPHAMMER_FORM_WEIGHT_MAX = 500.0

/** 水轮额定转速下限（转/分）：低于 1 转/分无法连续舂捣。 */
const val TRIPHAMMER_FORM_RPM_MIN = 1.0

/** 水轮额定转速上限（转/分）：60 转/分为木轮机械的安全上限。 */
const val TRIPHAMMER_FORM_RPM_MAX = 60.0

/**
 * 错误码：以整数语义返回，不抛异常。
 * 为什么用枚举而不是裸 Int：调用方按标签判断，避免散落的魔数；边界兜底时也能逐码回溯。
 */
enum class TriphammerFormCode(val label: String) {
    OK("形制合格"),
    RADIUS_INVALID("水轮半径越界"),
    LEVER_INVALID("碓杆长越界"),
    HEAD_INVALID("碓头重越界"),
    RPM_INVALID("额定转速越界"),
    GEOMETRY_INVALID("轮径大于杆长，无法抬锤"),
    NOT_FINITE("参数含 NaN 或无穷");

    /** 是否为可入算状态；只有 OK 允许进入物理计算分支。 */
    val valid: Boolean get() = this == OK
}

/**
 * 碓身形制输入规格。
 * @param wheelRadius 水轮半径（米），凸轮抬升行程近似取半径；
 * @param leverLength 碓杆长（米），支点到碓头作用点的杠杆臂；
 * @param headWeight 碓头重（千克），用于算冲击功；
 * @param nominalRpm 水轮额定转速（转/分），单凸轮每转一周抬锤一次。
 */
data class TriphammerFormSpec(
    val wheelRadius: Double,
    val leverLength: Double,
    val headWeight: Double,
    val nominalRpm: Double
) {
    /** 是否空身：四段全零即未配置，供 Host 先走 Empty 分支。 */
    val isBlank: Boolean
        get() = wheelRadius == 0.0 && leverLength == 0.0 &&
            headWeight == 0.0 && nominalRpm == 0.0

    /** 空规格：四个量都为 0，供兜底态占位，绝不返回 null。 */
    companion object {
        val Empty = TriphammerFormSpec(0.0, 0.0, 0.0, 0.0)
    }
}

/**
 * 区间集中托管：把四个字段的上下限判断收进一处，Host 与测试共用同一口径，
 * 避免判断条件在多个文件里各写一遍后漂移。
 */
object TriphammerFormBounds {

    /** 轮半径是否落在 [MIN, MAX]；非有限值由调用方先挡，这里只比大小。 */
    fun radiusOk(v: Double): Boolean =
        v >= TRIPHAMMER_FORM_RADIUS_MIN && v <= TRIPHAMMER_FORM_RADIUS_MAX

    /** 碓杆长是否落在合法区间。 */
    fun leverOk(v: Double): Boolean =
        v >= TRIPHAMMER_FORM_LEVER_MIN && v <= TRIPHAMMER_FORM_LEVER_MAX

    /** 碓头重是否落在合法区间。 */
    fun weightOk(v: Double): Boolean =
        v >= TRIPHAMMER_FORM_WEIGHT_MIN && v <= TRIPHAMMER_FORM_WEIGHT_MAX

    /** 额定转速是否落在合法区间。 */
    fun rpmOk(v: Double): Boolean =
        v >= TRIPHAMMER_FORM_RPM_MIN && v <= TRIPHAMMER_FORM_RPM_MAX
}

/**
 * 几何体检结果：行程比与是否可抬锤。
 * 行程比 = 轮半径 / 杆长；超过 1 时几何上抬不起来，单列出来便于上层先看几何再看区间。
 */
data class TriphammerFormGeometryCheck(val ratio: Double, val sound: Boolean)

/**
 * 逐字段体检结果：四个布尔分别对应四个入参，上层可按字段定位越界项。
 * 为什么不用一个总布尔：总布尔只能说“不行”，字段级结果才能说清哪一段要回退。
 */
data class TriphammerFormFieldCheck(
    val radiusOk: Boolean,
    val leverOk: Boolean,
    val weightOk: Boolean,
    val rpmOk: Boolean
) {
    /** 四段全部合格才允许进入物理计算分支。 */
    val allOk: Boolean get() = radiusOk && leverOk && weightOk && rpmOk
}

/**
 * 宿主状态三态：合格入算 / 越界说明 / 空态。
 * 为什么不用单一 data class 塞可空字段：越界时物理量没有意义，分开声明让调用方穷举分支。
 */
sealed interface TriphammerFormState {

    /** 形制合格，附带一次抬锤的完整工艺量。 */
    data class Ready(
        val spec: TriphammerFormSpec,
        val angleDeg: Double,
        val raisedHeightM: Double,
        val impactEnergyJ: Double,
        val strokesPerMinute: Double
    ) : TriphammerFormState

    /** 越界或非法：错误码 + 人读原因，物理量留空（用 Ready 之外的形态承载）。 */
    data class Invalid(val code: TriphammerFormCode, val reason: String) : TriphammerFormState

    /** 空态：调用方未给规格时落此态，保持非 null。 */
    data object Empty : TriphammerFormState
}
