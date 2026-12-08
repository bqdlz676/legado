package io.legado.app.core.host.bronzetripodform

import kotlin.math.PI

/**
 * 鼎形器形制推算主机（form 包执行层）。
 *
 * 口径：输入器高（毫米）、口径（毫米）、耳数，输出容积、重心高度、承重余量。
 * 为什么全部走错误码而不是异常：器物注记要批量落库，单件坏数据不能掀翻整批；
 * 调用方按 code 分流即可，统计层只收 isValid 的样本。
 */
class BronzeTripodFormHost {

    /** 腹深占器高比例：鼎腹约占全高六成，余下为足与耳外廓，取 0.62。 */
    private val bodyDepthRatio = 0.62

    /** 足高占器高比例：三足撑起腹底，重心起算面从足底计，取 0.22。 */
    private val footHeightRatio = 0.22

    /** 腹底径相对口径的收分：腹底略小于口沿，圆台收分取 0.80。 */
    private val bottomDiameterRatio = 0.80

    /** 单耳额定承重系数：口径平方越大耳根越粗，按毫米方折算千克，取 6.0e-4。 */
    private val earLoadFactor = 6.0e-4

    /** 壁厚占口径比例：粗略壁厚参照，不替代实物测绘，取 0.06。 */
    private val wallThicknessRatio = 0.06

    /**
     * 推算一件鼎形器。
     *
     * 判定顺序：先查浮点是否有限，再依次查器高、口径、耳数，最后查尺寸上下限。
     * 顺序有意为之：非有限值若先参与比较会静默变 NaN 结果，必须最先拦。
     *
     * @param heightMm 器高（毫米）
     * @param mouthMm 口径（毫米）
     * @param earCount 耳数（非负整数）
     * @return 定型结果；任何非法输入都返回确定对象，不抛异常、不返 null。
     */
    fun compute(heightMm: Double, mouthMm: Double, earCount: Int): BronzeTripodFormModel {
        if (!isFinite(heightMm) || !isFinite(mouthMm)) {
            return BronzeTripodFormModel.fail(
                FORM_CODE_NON_FINITE, "器高或口径含 NaN/无穷，不能成器", heightMm, mouthMm, earCount,
            )
        }
        if (heightMm <= 0.0) {
            return BronzeTripodFormModel.fail(
                FORM_CODE_HEIGHT_INVALID, "器高须为正数", heightMm, mouthMm, earCount,
            )
        }
        if (mouthMm <= 0.0) {
            return BronzeTripodFormModel.fail(
                FORM_CODE_MOUTH_INVALID, "口径须为正数", heightMm, mouthMm, earCount,
            )
        }
        if (earCount < 0) {
            return BronzeTripodFormModel.fail(
                FORM_CODE_EARS_INVALID, "耳数不得为负", heightMm, mouthMm, earCount,
            )
        }
        if (heightMm > FORM_MAX_HEIGHT_MM) {
            return BronzeTripodFormModel.fail(
                FORM_CODE_OVERSIZE, "器高超极巨上限，按残件不计", heightMm, mouthMm, earCount,
            )
        }
        if (heightMm < FORM_MIN_HEIGHT_MM) {
            return BronzeTripodFormModel.fail(
                FORM_CODE_UNDERSIZE, "器高低于极微下限，量测不可靠", heightMm, mouthMm, earCount,
            )
        }
        return buildValid(heightMm, mouthMm, earCount)
    }

    /**
     * 有效样本的几何推算。
     * 腹身按圆台处理：上口即口径，下口按收分缩放，腹深按器高比例切出。
     */
    private fun buildValid(heightMm: Double, mouthMm: Double, earCount: Int): BronzeTripodFormModel {
        val bodyDepth = heightMm * bodyDepthRatio
        val footHeight = heightMm * footHeightRatio
        val topD = mouthMm
        val bottomD = mouthMm * bottomDiameterRatio

        val volumeMm3 = frustumVolume(bodyDepth, topD, bottomD)
        val centerGravityMm = footHeight + frustumCenterAboveBase(bodyDepth, topD, bottomD)
        val selfWeightKg = volumeMm3 / 1000.0 * FORM_BRONZE_DENSITY_G_PER_CM3 / 1000.0
        val ratedLoadKg = earCount * mouthMm * mouthMm * earLoadFactor
        val loadMarginKg = ratedLoadKg - selfWeightKg

        return BronzeTripodFormModel(
            heightMm = heightMm,
            mouthMm = mouthMm,
            earCount = earCount,
            volumeMm3 = volumeMm3,
            centerGravityMm = centerGravityMm,
            loadMarginKg = loadMarginKg,
            code = FORM_CODE_OK,
            note = "圆台腹身推算；余量为额定耳承重减自重，负值表示偏危",
        )
    }

    /**
     * 圆台容积：V = π/12 · h · (D上² + D上·D下 + D下²)。
     * 为什么用圆台而非圆柱：鼎腹口宽底窄，圆柱会高估下腹容积；圆台是形制上更贴的简化。
     */
    private fun frustumVolume(height: Double, topD: Double, bottomD: Double): Double {
        val sum = topD * topD + topD * bottomD + bottomD * bottomD
        return PI / 12.0 * height * sum
    }

    /**
     * 圆台重心距自身底面高度。
     * 均质圆台重心偏向粗端；公式按直径平方项加权，足高另在外部叠加。
     */
    private fun frustumCenterAboveBase(height: Double, topD: Double, bottomD: Double): Double {
        val numerator = topD * topD + 2.0 * topD * bottomD + 3.0 * bottomD * bottomD
        val denominator = 4.0 * (topD * topD + topD * bottomD + bottomD * bottomD)
        return height * numerator / denominator
    }

    /** 批量推算：逐条独立落码，单条坏值不影响其余条目，供统计层直接收列表。 */
    fun computeAll(inputs: List<Triple<Double, Double, Int>>): List<BronzeTripodFormModel> {
        return inputs.map { compute(it.first, it.second, it.third) }
    }

    /**
     * 估算壁厚（毫米）。
     * 壁厚随口径放大：口径越大壁越要厚才不变形，取口径的 6% 作形制注记；
     * 适用条件：仅作粗略壁厚参照，不替代实物测绘。
     */
    fun wallThicknessMm(mouthMm: Double): Double = mouthMm * wallThicknessRatio

    /**
     * 单耳额定承重（千克）。
     * 耳根强度随口径平方增长，系数与整机承重口径一致；多耳承重由调用方乘耳数。
     */
    fun earBearingEachKg(mouthMm: Double): Double = mouthMm * mouthMm * earLoadFactor

    /** 腹深（毫米）：器高乘腹深比，供外层形制注记与重心区间复核。 */
    fun bodyDepthOf(heightMm: Double): Double = heightMm * bodyDepthRatio

    /** 足高（毫米）：重心起算面从足底计，外层据此复核重心是否落在腹身之内。 */
    fun footHeightOf(heightMm: Double): Double = heightMm * footHeightRatio

    /**
     * 两件器形横向对照。
     * 各维度独立比较：容积、重心高低、承重余量；入参应为有效样本，
     * 非法样本几何字段为零，对照无意义，调用方需先过滤 isValid。
     */
    fun compare(a: BronzeTripodFormModel, b: BronzeTripodFormModel): FormCompareResult {
        return FormCompareResult(
            aVolumeBigger = a.volumeMm3 > b.volumeMm3,
            aCenterLower = a.centerGravityMm < b.centerGravityMm,
            aMarginBigger = a.loadMarginKg > b.loadMarginKg,
            tieVolume = a.volumeMm3 == b.volumeMm3,
        )
    }

    /**
     * 耳数规整：负值在正式推算前先拦；这里只给展示用规整值，不改写落码结果。
     * 适用条件：外层做表单回显时把负耳数归 0，避免界面出现负值。
     */
    fun sanitizeEarCount(earCount: Int): Int = if (earCount < 0) 0 else earCount

    /**
     * 口径器高比：口径除以器高，反映器形是偏宽扁还是偏瘦高。
     * 适用条件：形制分类注记用；入参应为正数，调用方先完成合法性判定。
     */
    fun mouthHeightRatio(mouthMm: Double, heightMm: Double): Double {
        if (heightMm <= 0.0) {
            return 0.0
        }
        return mouthMm / heightMm
    }

    /**
     * 稳定性判读：重心低于腹高中点视为稳，高于则视为头重脚轻。
     * 只给形制倾向判断，不替代实测倾覆复核；非法样本重心为零，判读无意义。
     */
    fun isStable(model: BronzeTripodFormModel): Boolean {
        if (!model.isValid) {
            return false
        }
        return model.centerGravityMm < model.heightMm * 0.5
    }

    /** 有限性判断：NaN 与正负无穷都视为不可用。 */
    private fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()
}
