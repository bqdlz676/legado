package io.legado.app.core.host.bronzetripodform

/**
 * 鼎形器形制注记模型（form 包）。
 * 只做器物形制层面的尺寸—容积—重心—承重余量推算，不接平台、不做持久化。
 * 适用条件：输入为毫米量级的器高、口径与耳数；越界情形一律以错误码落库，不抛异常。
 */

/** 推算成功：三项几何与承重结果均为有限值。 */
const val FORM_CODE_OK = 0

/** 器高非法：必须为正有限值；零、负、空引用在调用侧先归一再判。 */
const val FORM_CODE_HEIGHT_INVALID = 1

/** 口径非法：口径决定腹径，非正则无法成器。 */
const val FORM_CODE_MOUTH_INVALID = 2

/** 耳数非法：耳数只允许非负整数，负耳数在现实器形上不存在。 */
const val FORM_CODE_EARS_INVALID = 3

/** 含 NaN 或无穷：浮点异常值不能参与几何推算，单独成码以便上游甄别。 */
const val FORM_CODE_NON_FINITE = 4

/** 超上限：器高超过可量测的极巨阈值，再推算会使容积与承重溢出。 */
const val FORM_CODE_OVERSIZE = 5

/** 低于下限：器高小到量测下限以下，视为极微残件，不进入正式排序。 */
const val FORM_CODE_UNDERSIZE = 6

/** 器高上限（毫米）：超过即按极巨处理；取十厘米—十米跨度上的保守边界。 */
const val FORM_MAX_HEIGHT_MM = 10000.0

/** 器高下限（毫米）：低于此值视为极微，避免分母趋零把重心算飞。 */
const val FORM_MIN_HEIGHT_MM = 1.0e-3

/** 青铜密度（克每立方厘米）：承重余量估算自重时用，取铸铜常见区间中值。 */
const val FORM_BRONZE_DENSITY_G_PER_CM3 = 8.5

/**
 * 鼎形器注记结果。
 *
 * @param heightMm 原始器高（毫米），非法入参原样保留便于溯源。
 * @param mouthMm 原始口径（毫米）。
 * @param earCount 原始耳数。
 * @param volumeMm3 推算容积（立方毫米）；非法时回退为 0。
 * @param centerGravityMm 推算重心距底高度（毫米）；非法时回退为 0。
 * @param loadMarginKg 承重余量（千克）：额定耳部承重减自重；非法时回退为 0。
 * @param code 结果错误码，见 FORM_CODE_* 常量。
 * @param note 人话注记，说明落码原因或推算口径。
 */
data class BronzeTripodFormModel(
    val heightMm: Double,
    val mouthMm: Double,
    val earCount: Int,
    val volumeMm3: Double,
    val centerGravityMm: Double,
    val loadMarginKg: Double,
    val code: Int,
    val note: String,
) {

    /** 是否为有效器形：只有成功码才算入后续统计与排序。 */
    val isValid: Boolean
        get() = code == FORM_CODE_OK

    companion object {

        /** 全零兜底对象：任何非法分支都返回它的派生副本，保证上游拿不到 null。 */
        val EMPTY = BronzeTripodFormModel(
            heightMm = 0.0,
            mouthMm = 0.0,
            earCount = 0,
            volumeMm3 = 0.0,
            centerGravityMm = 0.0,
            loadMarginKg = 0.0,
            code = FORM_CODE_HEIGHT_INVALID,
            note = "空器形兜底",
        )

        /** 按错误码与注记造一个全零结果；几何字段不做半截推算，避免脏数据流入统计。 */
        fun fail(code: Int, note: String, heightMm: Double, mouthMm: Double, earCount: Int): BronzeTripodFormModel {
            return BronzeTripodFormModel(
                heightMm = heightMm,
                mouthMm = mouthMm,
                earCount = earCount,
                volumeMm3 = 0.0,
                centerGravityMm = 0.0,
                loadMarginKg = 0.0,
                code = code,
                note = note,
            )
        }
    }
}

/**
 * 两件器形横向对照结果。
 * 各布尔位独立成立，便于外层逐项复核，不打包成单一胜负结论。
 */
data class FormCompareResult(
    val aVolumeBigger: Boolean,
    val aCenterLower: Boolean,
    val aMarginBigger: Boolean,
    val tieVolume: Boolean,
)

/** 错误码到人话注记的固定对照；落码分支排查时直接查表，不重新推断。 */
fun describeCode(code: Int): String = when (code) {
    FORM_CODE_OK -> "推算成功"
    FORM_CODE_HEIGHT_INVALID -> "器高非法"
    FORM_CODE_MOUTH_INVALID -> "口径非法"
    FORM_CODE_EARS_INVALID -> "耳数非法"
    FORM_CODE_NON_FINITE -> "含非有限值"
    FORM_CODE_OVERSIZE -> "极巨超限"
    FORM_CODE_UNDERSIZE -> "极微低于下限"
    else -> "未知码"
}
