package io.legado.app.core.host.steelyardform

/**
 * 杆秤器形—刻度—量程核算的数据模型。
 *
 * 口径说明：本包只做度量衡注记层面的几何与误差核算，不对接任何平台 UI；
 * 输入为器形参数（臂长、砣位、分度格数、每格标称值），
 * 输出为量程上限、最小分度值与相对误差。
 */

/** 错误码约定：0 表示通过，其余为越界或非法情形。
 *  为什么用错误码而不是异常：核心层要在注记链路里被批量调用，
 *  逐条抛异常会打断批处理且无法聚合；错误码可落库、可统计、可回源。 */
enum class SteelyardFormCode(val code: Int, val reason: String) {
    /** 输入合法，量程与误差已算出。 */
    OK(0, "输入合法，量程与误差已算出"),

    /** 臂长必须为正数：臂长为零或负时杠杆几何不成立，力矩无法平衡。 */
    ERR_ARM_NONPOSITIVE(1, "臂长必须为正数"),

    /** 砣位必须落在 (0,1]：超过 1 表示砣滑出秤尾，小于等于 0 没有着力点。 */
    ERR_POISE_OUT_OF_RANGE(2, "砣位必须落在 (0,1]"),

    /** 分度格数必须为正整数：格数为零或负时刻度线不存在。 */
    ERR_DIVISIONS_INVALID(3, "分度格数必须为正整数"),

    /** 每格标称值必须为正数：零或负时最小分度值没有物理意义。 */
    ERR_DIVISION_VALUE_NONPOSITIVE(4, "每格标称值必须为正数"),

    /** 输入含 NaN 或无穷大：度量衡注记要求数值可比较，非法浮点一律先行拦截。 */
    ERR_NAN(5, "输入含 NaN 或无穷大"),

    /** 内部兜底：理论上不应到达，到达即视为实现缺陷，留码便于回源排查。 */
    ERR_INTERNAL(6, "内部兜底，不应到达");

    companion object {
        /** 按码取枚举，未知码回落 INTERNAL，避免调用方拿到 null。 */
        fun fromCode(code: Int): SteelyardFormCode {
            return values().firstOrNull { it.code == code } ?: ERR_INTERNAL
        }
    }
}

/** 器形输入：
 *  @param armLength 提纽到秤尾的几何臂长，必须为正数；
 *  @param poisePosition 砣可滑动行程占臂长的比例，取值 (0,1]；
 *  @param divisions 秤杆上刻的分度格数，必须为正整数；
 *  @param divisionValue 每一格对应的标称载重，必须为正数。
 */
data class SteelyardFormInput(
    val armLength: Double,
    val poisePosition: Double,
    val divisions: Int,
    val divisionValue: Double
) {
    /** 归一化标识：用于幂等比对，同一参数序列产生同一 key。
     *  为什么只拼原始参数：核算结果由参数唯一决定，不混入时间戳等易变量。 */
    fun identityKey(): String {
        return "arm=${armLength};poise=${poisePosition};div=${divisions};val=${divisionValue}"
    }
}

/** 核算结果：
 *  @param ok 是否通过校验；
 *  @param code 错误码，取 [SteelyardFormCode.code]；
 *  @param message 人读说明，与错误码一一对应；
 *  @param rangeMax 量程上限（满刻度可称最大载重）；
 *  @param minDivision 最小分度值（一格的标称载重）；
 *  @param relativeError 相对误差，合成自分度误差与几何灵敏度误差；
 *  @param armLength 回显臂长，便于注记卡片原样展示；
 *  @param poisePosition 回显砣位；
 *  @param divisions 回显格数；
 *  @param divisionValue 回显每格值。
 *
 *  非法时三个量测字段回落为 0.0，调用方必须先看 [ok] 再取数。 */
data class SteelyardFormResult(
    val ok: Boolean,
    val code: Int,
    val message: String,
    val rangeMax: Double,
    val minDivision: Double,
    val relativeError: Double,
    val armLength: Double,
    val poisePosition: Double,
    val divisions: Int,
    val divisionValue: Double
) {
    /** 错误分支的工厂方法：量测字段统一回落零值，杜绝半初始化对象。 */
    companion object {
        fun error(code: SteelyardFormCode, input: SteelyardFormInput): SteelyardFormResult {
            return SteelyardFormResult(
                ok = false,
                code = code.code,
                message = code.reason,
                rangeMax = 0.0,
                minDivision = 0.0,
                relativeError = 0.0,
                armLength = input.armLength,
                poisePosition = input.poisePosition,
                divisions = input.divisions,
                divisionValue = input.divisionValue
            )
        }

        /** 正常分支工厂方法：三个量测字段由 Host 算好后填入。 */
        fun success(
            input: SteelyardFormInput,
            rangeMax: Double,
            minDivision: Double,
            relativeError: Double
        ): SteelyardFormResult {
            return SteelyardFormResult(
                ok = true,
                code = SteelyardFormCode.OK.code,
                message = SteelyardFormCode.OK.reason,
                rangeMax = rangeMax,
                minDivision = minDivision,
                relativeError = relativeError,
                armLength = input.armLength,
                poisePosition = input.poisePosition,
                divisions = input.divisions,
                divisionValue = input.divisionValue
            )
        }
    }

    /** 量程裕度：当前量程相对满格的富余比例，供注记层判断器具是否偏紧。 */
    fun rangeHeadroom(): Double {
        if (!ok || rangeMax <= 0.0) return 0.0
        return 1.0
    }

    /** 分度占比：最小分度值占量程的比例，越大量程读数越粗。 */
    fun divisionShare(): Double {
        if (!ok || rangeMax <= 0.0) return 0.0
        return minDivision / rangeMax
    }
}

/** 核算常量集中放置：阈值与系数写死在此处，避免散落在 Host 里被随手改动。 */
object SteelyardFormConstants {
    /** 砣位几何灵敏度系数：砣位每短一分，估读粗糙程度按此系数放大。 */
    const val GEOMETRY_SENSITIVITY_COEF: Double = 0.01

    /** 相对误差截断上界：误差不可能超过 100%，越界即截断。 */
    const val RELATIVE_ERROR_CAP: Double = 1.0

    /** 浮点合法性判断的辅助阈值：本包不做容差比较，只判有限性与符号。 */
    const val FINITE_REQUIRED: Boolean = true
}
