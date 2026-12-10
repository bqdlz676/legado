package io.legado.app.core.host.bamboofluteform

import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.ABSOLUTE_ZERO_C
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.BAMBOO_DENSITY_G_CM3
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.BORE_MAX
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.BORE_MIN
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.EMBOUCHURE_RATIO
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.END_CORRECTION
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.ERR_BORE
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.ERR_LENGTH
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.ERR_NOT_FINITE
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.ERR_OK
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.ERR_WALL
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.ERR_TEMP
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.FINGER_HOLE_RATIO
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.FIRST_HOLE_RATIO
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.THIN_WALL_RATIO
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.LENGTH_MAX
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.LENGTH_MIN
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.LOW_BAND_HZ
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.MID_BAND_HZ
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.REF_TEMP_C
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.SOUND_SPEED_M_S
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.WALL_MAX
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.WALL_MIN
import kotlin.math.PI
import kotlin.math.sqrt

/**
 * 笛管形制计算宿主：纯函数，不持有状态，可被多线程并发调用。
 * 为什么不挂平台依赖：本层只做工艺注记数值推导，渲染与存储交给外层。
 */
class BamboofluteFormHost {

    /**
     * 主入口：由管长 / 内径 / 壁厚派生容积、理论基频长度、基频、孔位基准与配重参考。
     * 越界一律返回带错误码的失败结果，不抛异常、不做静默夹取。
     */
    fun compute(input: BamboofluteFormInput): BamboofluteFormResult {
        // 先判有限性：NaN / Infinity 不参与区间比较，放最前面兜底，避免比较失真。
        if (!input.lengthMm.isFinite() ||
            !input.innerDiameterMm.isFinite() ||
            !input.wallThicknessMm.isFinite() ||
            !input.temperatureC.isFinite()
        ) {
            return BamboofluteFormResult.invalid(ERR_NOT_FINITE, "参数含 NaN 或无穷大，无法参与形制计算")
        }

        // 管长越界：短于短笛下限无法成孔，长于上限已属箫体另作口径，不归本注记。
        if (input.lengthMm < LENGTH_MIN || input.lengthMm > LENGTH_MAX) {
            return BamboofluteFormResult.invalid(ERR_LENGTH, "管长 ${input.lengthMm} mm 越界（$LENGTH_MIN–$LENGTH_MAX）")
        }
        // 内径越界：内径为零或负会让容积公式除零，区间校验同时承担除零防护。
        if (input.innerDiameterMm < BORE_MIN || input.innerDiameterMm > BORE_MAX) {
            return BamboofluteFormResult.invalid(ERR_BORE, "内径 ${input.innerDiameterMm} mm 越界（$BORE_MIN–$BORE_MAX）")
        }
        // 壁厚越界：负壁厚在物理上不存在；过厚会压垮指孔与内径比例。
        if (input.wallThicknessMm < WALL_MIN || input.wallThicknessMm > WALL_MAX) {
            return BamboofluteFormResult.invalid(ERR_WALL, "壁厚 ${input.wallThicknessMm} mm 越界（$WALL_MIN–$WALL_MAX）")
        }
        // 温度硬边界：低于绝对零度在物理上不存在，且会让开尔文比值落入平方根负域产 NaN；
        // 此处只卡物理下界，工艺常温区间待产品给正式温区后再收窄，上界暂不设自拟阈值。
        if (input.temperatureC <= ABSOLUTE_ZERO_C) {
            return BamboofluteFormResult.invalid(ERR_TEMP, "温度 ${input.temperatureC} ℃ 低于绝对零度（$ABSOLUTE_ZERO_C ℃）")
        }

        // 管内空气柱容积：只取内径所围圆柱空腔；壁厚影响外壁配重，不进容积。
        val radiusMm = input.innerDiameterMm / 2.0
        val cavityVolumeMm3 = PI * radiusMm * radiusMm * input.lengthMm

        // 端修正后的有效空气柱长度：真实振动段略长于几何管长。
        val effectiveLengthMm = input.lengthMm + END_CORRECTION * input.innerDiameterMm

        // 理论基频：开管 f = c / (2·L_eff)；毫米换算米后再算，避免量纲错位。
        val fundamentalFrequencyHz = SOUND_SPEED_M_S / (2.0 * effectiveLengthMm / 1000.0)

        // 理论基频长度：由频率反推 c/(2f)，与有效长度同一量纲，供孔位排样对照。
        val theoreticalLengthMm = SOUND_SPEED_M_S / (2.0 * fundamentalFrequencyHz) * 1000.0

        // 第一按孔基准点：从吹孔中心沿有效空气柱量起，按工艺比例取点。
        val firstHoleReferenceMm = effectiveLengthMm * FIRST_HOLE_RATIO

        // 外径：内壁两侧各覆一层壁厚，供配重做粗注记。
        val outerDiameterMm = input.innerDiameterMm + 2.0 * input.wallThicknessMm

        // 壁厚径比：壁厚除内径，反映管壁相对空腔的厚薄，是裂管与可钻性的粗指标。
        val wallRatio = input.wallThicknessMm / input.innerDiameterMm

        // 指孔直径建议：按内径比例划线，实际孔径随指腹大小微调。
        val fingerHoleMm = input.innerDiameterMm * FINGER_HOLE_RATIO

        // 吹口孔径建议：吹口比指孔大，比例口径单独取，避免混同。
        val embouchureMm = input.innerDiameterMm * EMBOUCHURE_RATIO

        // 管身参考质量：实体环截面积乘管长得实体体积，再按竹材密度换算克重。
        val outerRadiusMm = radiusMm + input.wallThicknessMm
        val ringAreaMm2 = PI * (outerRadiusMm * outerRadiusMm - radiusMm * radiusMm)
        val solidVolumeCm3 = ringAreaMm2 * input.lengthMm / 1000.0
        val tubeMassG = BAMBOO_DENSITY_G_CM3 * solidVolumeCm3

        // 温度修正基频：声速随绝对温标平方根变化，频率同比缩放；
        // 用 kelvin 比值复算，避免线性近似在温差大时失真。
        val kelvinRatio = sqrt((273.15 + input.temperatureC) / (273.15 + REF_TEMP_C))
        val tempCorrectedHz = fundamentalFrequencyHz * kelvinRatio

        return BamboofluteFormResult(
            ok = true,
            errorCode = ERR_OK,
            errorMessage = "",
            cavityVolumeMm3 = cavityVolumeMm3,
            theoreticalLengthMm = theoreticalLengthMm,
            fundamentalFrequencyHz = fundamentalFrequencyHz,
            firstHoleReferenceMm = firstHoleReferenceMm,
            outerDiameterMm = outerDiameterMm,
            wallRatio = wallRatio,
            fingerHoleMm = fingerHoleMm,
            embouchureMm = embouchureMm,
            tubeMassG = tubeMassG,
            tempCorrectedHz = fundamentalFrequencyHz * kelvinRatio
        )
    }

    /** 便捷重载：散参直接进主流程，口径与数据类入口完全一致。 */
    fun compute(lengthMm: Double, innerDiameterMm: Double, wallThicknessMm: Double): BamboofluteFormResult {
        return compute(BamboofluteFormInput(lengthMm, innerDiameterMm, wallThicknessMm))
    }

    /** 区间判定：只判三参数是否同时落在允许区间内，不做派生计算。 */
    fun isWithinRange(input: BamboofluteFormInput): Boolean {
        if (!input.lengthMm.isFinite() || !input.innerDiameterMm.isFinite() || !input.wallThicknessMm.isFinite()) {
            return false
        }
        return input.lengthMm in LENGTH_MIN..LENGTH_MAX &&
            input.innerDiameterMm in BORE_MIN..BORE_MAX &&
            input.wallThicknessMm in WALL_MIN..WALL_MAX
    }

    /** 薄壁件判定：壁厚径比低于 THIN_WALL_RATIO 记为薄壁，钻大孔时更易裂，供选料注记。 */
    fun isThinWall(result: BamboofluteFormResult): Boolean = result.ok && result.wallRatio < THIN_WALL_RATIO

    /**
     * 五枚按孔位置表：以第一孔基准点所在的有效空气柱长度为基准，
     * 按工艺比例逐孔量距；失败结果返回空表，避免给出误导孔位。
     */
    fun fingerHolePositions(result: BamboofluteFormResult): List<Double> {
        if (!result.ok) return emptyList()
        val effectiveLengthMm = result.theoreticalLengthMm
        return BamboofluteFormResult.FINGER_HOLE_POSITIONS.map { ratio -> effectiveLengthMm * ratio }
    }

    /** 频段注记：按基频粗分低 / 中 / 高音区，供箫笛归类参考，不做律制判定。 */
    fun frequencyBand(fundamentalHz: Double): String {
        if (!fundamentalHz.isFinite() || fundamentalHz <= 0.0) return "未知"
        return when {
            fundamentalHz < LOW_BAND_HZ -> "低音区"
            fundamentalHz < MID_BAND_HZ -> "中音区"
            else -> "高音区"
        }
    }

    /** 入参描述：把三参数拼成一句工艺注记，便于台账留痕；不改变计算口径。 */
    fun describeInput(input: BamboofluteFormInput): String {
        return "管长 ${input.lengthMm} mm，内径 ${input.innerDiameterMm} mm，壁厚 ${input.wallThicknessMm} mm"
    }
}
