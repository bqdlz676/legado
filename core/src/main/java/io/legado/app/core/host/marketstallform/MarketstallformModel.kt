package io.legado.app.core.host.marketstallform

/**
 * 摊面测算（市肆口径：只做城市生活注记，不接交易、不接摊位排位落图）。
 *
 * 本模型只承载不可变数据：输入原始尺寸，输出测算结果或错误码，
 * 计算规则全部落在 Host，Stats 只做批量汇总，三者互不反向依赖。
 */

/** 摊面输入：宽（米，沿摊位并列方向）、进深（米，临街向内方向）、档位数。 */
data class FormInput(
    val width: Double,
    val depth: Double,
    val stalls: Int
)

/**
 * 测算成功结果。
 * @param stalls 原始档位数，随结果带回供批量汇总溯源
 * @param stallArea 单档面积（平方米），等于总摊面除以档位数
 * @param aisleWidth 通道净宽（米），档间与端头过道均分后的宽度
 * @param capacity 摊面同时可容人流（人），按有效通行面积乘通行密度再按过道宽窄折减
 * @param density 本次采用的通行密度（人/平方米），写进结果便于回溯口径
 */
data class FormMeasure(
    val stalls: Int,
    val stallArea: Double,
    val aisleWidth: Double,
    val capacity: Double,
    val density: Double
)

/** 测算失败结果：错误码 + 中文说明。越界输入一律走本对象，Host 不抛异常。 */
data class FormError(
    val code: Int,
    val message: String
)

/**
 * 出参封闭类型。
 * 为什么用 sealed 而不是可空返回值：调用方必须显式分支取成功或失败，
 * 编译期就能堵住漏判错误码的路径；成功对象内部字段也不为 null。
 */
sealed class FormOutcome {
    /** 测算成立，携带 [measure]。 */
    data class Ok(val measure: FormMeasure) : FormOutcome()

    /** 测算不成立，携带 [error]。 */
    data class Fail(val error: FormError) : FormOutcome()
}

/**
 * 单档面积分档。
 * 分档依据普通零售摊的经验面积：四平米以下为小档，四到八平米为标准档，八平米以上为大档。
 */
enum class StallTier(val label: String) {
    SMALL("小档"),
    STANDARD("标准档"),
    LARGE("大档")
}

/** 通道宽体感分级：宽松可并行穿行，适中可双人错身，拥挤仅容侧身。 */
enum class CrowdLevel(val label: String) {
    LOOSE("宽松"),
    COMFORTABLE("适中"),
    CROWDED("拥挤")
}

/** 面积分档计数：供汇总侧展示摊面结构，三个桶互不重叠。 */
data class StallTierCount(
    val small: Int,
    val standard: Int,
    val large: Int
)

/** 体感分级计数：与 [CrowdLevel] 一一对应。 */
data class CrowdLevelCount(
    val loose: Int,
    val comfortable: Int,
    val crowded: Int
)

/** 错误码枚举：集中编号，便于测试与后续排障对照，避免散落魔法数字。 */
enum class FormErrorCode(val code: Int, val label: String) {
    /** 输入含 NaN 或无穷大，无法参与几何计算。 */
    NOT_A_FINITE_NUMBER(101, "输入不是有限数值"),

    /** 摊面宽为非正数，几何上不成立。 */
    WIDTH_NON_POSITIVE(102, "摊面宽必须大于 0"),

    /** 进深为非正数，几何上不成立。 */
    DEPTH_NON_POSITIVE(103, "摊面进深必须大于 0"),

    /** 档位数为非正整数。 */
    STALLS_NON_POSITIVE(104, "档位数必须大于 0"),

    /** 规模超出市集摊面物理上限，按极巨输入拦截。 */
    OVERSIZE(105, "摊面规模超出物理上限"),

    /** 尺寸低于摊面成立的最小粒度，按极微输入拦截。 */
    UNDERSIZE(106, "摊面尺寸低于最小成立粒度");

    /** 生成失败对象的便捷工厂，避免调用方手写错误码拼装。 */
    fun fail(message: String): FormOutcome.Fail =
        FormOutcome.Fail(FormError(code, message))
}
