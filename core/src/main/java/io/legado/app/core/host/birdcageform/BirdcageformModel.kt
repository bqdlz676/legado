package io.legado.app.core.host.birdcageform

/**
 * 笼体形制注记（birdcageform）。
 * 口径：只做笼作工艺的形制测算（笼径 / 笼高 / 条距 → 需条数、单条长、笼腔体积），
 * 不涉及竹编、竹刻、斗笠、草编、竹筷等其他工艺包。
 * 本模型只承载不可变数值与错误码，不含任何平台依赖。
 */

/** 校验通过，可进入几何计算。 */
const val FORMAT_OK = 0

/** 入参含 NaN：NaN 参与比较与除法会静默污染结果，必须最先拦下。 */
const val FORMAT_ERR_NAN = 1

/** 笼径为负：口径方向反了，圆柱几何不成立。 */
const val FORMAT_ERR_DIAMETER = 2

/** 笼径为零：内膛收口成线，不构成圆柱。 */
const val FORMAT_ERR_DIAMETER_ZERO = 9

/** 笼高为负：上下圈净高不能为负。 */
const val FORMAT_ERR_HEIGHT = 3

/** 条距为零：周长除条距会触发除零，必须在除法之前拦截。 */
const val FORMAT_ERR_SPACING_ZERO = 4

/** 条距为负：相邻竖条中距不能为负。 */
const val FORMAT_ERR_SPACING_NEG = 5

/** 笼径超出允许区间：小于下限笼腔不成形，大于上限常规扎圈不可承力。 */
const val FORMAT_ERR_DIAMETER_RANGE = 6

/** 笼高超出允许区间：超出工艺可绑扎的净高范围。 */
const val FORMAT_ERR_HEIGHT_RANGE = 7

/** 条距超出允许区间：过密无法穿条，过疏笼面失序。 */
const val FORMAT_ERR_SPACING_RANGE = 8

/** 笼径下限（毫米）：小于此值内膛无法成形。 */
const val DIAMETER_MIN = 20.0

/** 笼径上限（毫米）：超过此值单层笼圈难以承力。 */
const val DIAMETER_MAX = 500.0

/** 笼高下限（毫米）：净高不能低于此值。 */
const val HEIGHT_MIN = 20.0

/** 笼高上限（毫米）：常规笼作绑扎净高上限。 */
const val HEIGHT_MAX = 800.0

/** 条距下限（毫米）：过密处竖条互相挤压，无法穿入。 */
const val SPACING_MIN = 1.0

/** 条距上限（毫米）：过疏则笼面章法散乱。 */
const val SPACING_MAX = 60.0

/**
 * 形制入参。
 * @param diameter 笼径（毫米，内膛口径）
 * @param height 笼高（毫米，上下圈之间的净高）
 * @param spacing 条距（毫米，相邻竖条在圈上的中距）
 */
data class BirdcageformInput(
    val diameter: Double,
    val height: Double,
    val spacing: Double
)

/**
 * 形制测算结果。
 * 越界时 [valid] 为 false、[errorCode] 非零，数值字段回退为确定的零值，
 * 全链路不返回 null、不抛异常，供上层按错误码分流。
 */
data class BirdcageformResult(
    val valid: Boolean,
    val errorCode: Int,
    val message: String,
    /** 需竖条总数：按圈周长均分条距后向上取整，保证条距不超标。 */
    val barCount: Int,
    /** 单条长（毫米）：竖条净高；上下装圈的加长余量由装配工序另补。 */
    val barLength: Double,
    /** 笼腔体积（立方毫米）：按直圆柱内膛估算。 */
    val cavityVolume: Double,
    /** 圈周长（毫米）：留给工序复核条数与条距。 */
    val circumference: Double
)

/** 全部非法结果共用的零值构造，保证字段类型确定、非空。 */
fun invalidResult(errorCode: Int, message: String): BirdcageformResult =
    BirdcageformResult(
        valid = false,
        errorCode = errorCode,
        message = message,
        barCount = 0,
        barLength = 0.0,
        cavityVolume = 0.0,
        circumference = 0.0
    )

/** 上下圈数量：常规笼作一道上圈一道下圈，固定为二。 */
const val RING_COUNT = 2

/** 单条装圈余量（毫米）：竖条穿入圈孔后两头需留的绑扎长度。 */
const val MARGIN_DEFAULT = 8.0

/** 立方毫米到立方厘米的换算系数：1 cm³ = 1000 mm³。 */
const val MM3_PER_CM3 = 1000.0

/**
 * 可行区间注记：把三件套的上下限收成一个对象，便于工序包整体取用。
 */
data class BirdcageformBounds(
    val diameterMin: Double,
    val diameterMax: Double,
    val heightMin: Double,
    val heightMax: Double,
    val spacingMin: Double,
    val spacingMax: Double
)

/** 默认区间，与包内常量保持同一口径。 */
fun defaultBounds(): BirdcageformBounds = BirdcageformBounds(
    diameterMin = DIAMETER_MIN,
    diameterMax = DIAMETER_MAX,
    heightMin = HEIGHT_MIN,
    heightMax = HEIGHT_MAX,
    spacingMin = SPACING_MIN,
    spacingMax = SPACING_MAX
)

/**
 * 形制派生细目：在基础结果之上补笼面面积、实际条距、备料条长与厘米体积。
 * 非法结果的派生细目全部记零，不参与工艺估算。
 */
data class BirdcageformDetail(
    val base: BirdcageformResult,
    /** 笼面侧面积（平方毫米）：圈周长乘净高。 */
    val surfaceArea: Double,
    /** 实际条距（毫米）：周长除以实条数，反映落条后的真实疏密。 */
    val actualSpacing: Double,
    /** 备料单条长（毫米）：净高加上下装圈余量。 */
    val plannedBarLength: Double,
    /** 笼腔体积（立方厘米）：便于按常规容量口径读账。 */
    val volumeCubicCm3: Double
)
