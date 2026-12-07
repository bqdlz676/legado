package io.legado.app.core.host.fishnetknotform

/**
 * 网身形制模块的数据契约。
 * 本模块只做纯 JVM 计算：长、高、网目尺寸推网目数、耗线总长与展开面积，
 * 不触碰平台类型、时钟、随机数与日志，便于单测与云端 CI 复算。
 */

/** 形制输入规格：长、高、网目尺寸，单位统一毫米；输入可非法，由宿主件判码降级。 */
data class FormSpec(
    val lengthMm: Double,
    val heightMm: Double,
    val meshMm: Double
)

/** 校验失败码：越界与非法入参一律走码值返回，不抛异常，调用方可按码走兜底分支。 */
sealed class FormErrorCode {
    /** 网长为 NaN 或无穷大，无法参与除法与乘法。 */
    object LengthNotFinite : FormErrorCode()

    /** 网高为 NaN 或无穷大。 */
    object HeightNotFinite : FormErrorCode()

    /** 网目尺寸为 NaN 或无穷大，除零与目数推算都依赖它有限。 */
    object MeshNotFinite : FormErrorCode()

    /** 网长非正：长必须大于下限，否则网身不成立。 */
    object LengthNonPositive : FormErrorCode()

    /** 网高非正：高必须大于下限。 */
    object HeightNonPositive : FormErrorCode()

    /** 网目尺寸非正：目径为零或负会触发除零，先于计算拦截。 */
    object MeshNonPositive : FormErrorCode()

    /** 网长超上限：超巨网身不在本形制的设计区间内。 */
    object LengthOverLimit : FormErrorCode()

    /** 网高超上限。 */
    object HeightOverLimit : FormErrorCode()

    /** 网目尺寸超上限：目径过粗不属于结网工艺注记口径。 */
    object MeshOverLimit : FormErrorCode()

    /** 网目尺寸低于下限：目径过细，线径与结节工艺无法保证。 */
    object MeshBelowLimit : FormErrorCode()
}

/** 形制推算结果：全部量纲毫米，面积平方毫米；目数沿长、沿高分别取整后相乘。 */
data class FormResult(
    val lengthMm: Double,
    val heightMm: Double,
    val meshMm: Double,
    /** 沿网长方向可排的完整目数，向下取整，不足一目不计。 */
    val meshAlongLength: Long,
    /** 沿网高方向可排的完整目数，向下取整。 */
    val meshAlongHeight: Long,
    /** 总目数：长向目数 × 高向目数，任一向为零则整网无目。 */
    val meshTotal: Long,
    /** 单目耗线：四边目径加结节余量，结节余量按目径比例估算。 */
    val linePerMeshMm: Double,
    /** 上下纲边线总长：沿网身外围一圈的纲线长度。 */
    val borderLineMm: Double,
    /** 需线总长：目内线消耗 + 纲线消耗。 */
    val lineTotalMm: Double,
    /** 展开面积：长 × 高，形制口径下的名义面积。 */
    val areaMm2: Double,
    /** 填充率：目面实占面积 / 名义面积，衡量边缘余料多少，落在 0–1。 */
    val fillRatio: Double
)

/** 宿主状态机：待处理 / 推算就绪 / 判码失败，三态互斥，不允许空引用。 */
sealed class FormState {
    /** 尚未输入规格的初始态。 */
    object Idle : FormState()

    /** 推算成功，携带完整结果。 */
    data class Ready(val result: FormResult) : FormState()

    /** 判码失败，携带错误码与可读原因，原因仅作注记不参与计算。 */
    data class Failed(val code: FormErrorCode, val reason: String) : FormState()
}

/** 备料排程：把结节数、线束数、损耗率与满排结论打包，供施工卡片一次取齐。 */
data class FormSchedule(
    val knotCount: Long,
    val bundleCount: Long,
    val wasteRatio: Double,
    val fitsExactly: Boolean
)

/** 形制口径常量集中处：边界值在此改一处即可全模块生效。 */
object FormLimits {
    /** 长、高允许的下限：毫米级最小可制网身。 */
    const val MIN_DIM_MM: Double = 0.1

    /** 长、高允许的上限：超出按极巨输入判码。 */
    const val MAX_DIM_MM: Double = 1_000_000.0

    /** 网目尺寸下限：细目工艺下限。 */
    const val MIN_MESH_MM: Double = 0.1

    /** 网目尺寸上限：粗目工艺上限。 */
    const val MAX_MESH_MM: Double = 500.0

    /** 结节余量占目径比例：每打一结额外消耗的线长折算系数。 */
    const val KNOT_ALLOWANCE_RATIO: Double = 0.15

    /** 单目边数：方形目四边各一段线。 */
    const val MESH_SIDES: Double = 4.0
}
