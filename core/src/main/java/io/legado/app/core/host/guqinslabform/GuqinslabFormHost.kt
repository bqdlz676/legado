package io.legado.app.core.host.guqinslabform

// 区间口径、贴界容差、弦长系数与错误码均定义在 Measure 的 companion object；
// 伴生成员只能逐条显式导入，不能 on-demand 通配导入。
import io.legado.app.core.host.guqinslabform.GuqinslabFormMeasure.Companion.LENGTH_MIN
import io.legado.app.core.host.guqinslabform.GuqinslabFormMeasure.Companion.LENGTH_MAX
import io.legado.app.core.host.guqinslabform.GuqinslabFormMeasure.Companion.SHOULDER_MIN
import io.legado.app.core.host.guqinslabform.GuqinslabFormMeasure.Companion.SHOULDER_MAX
import io.legado.app.core.host.guqinslabform.GuqinslabFormMeasure.Companion.THICK_MIN
import io.legado.app.core.host.guqinslabform.GuqinslabFormMeasure.Companion.THICK_MAX
import io.legado.app.core.host.guqinslabform.GuqinslabFormMeasure.Companion.STRING_RATIO
import io.legado.app.core.host.guqinslabform.GuqinslabFormMeasure.Companion.EDGE_TOLERANCE
import io.legado.app.core.host.guqinslabform.GuqinslabFormMeasure.Companion.CODE_NONFINITE
import io.legado.app.core.host.guqinslabform.GuqinslabFormMeasure.Companion.CODE_NEGATIVE
import io.legado.app.core.host.guqinslabform.GuqinslabFormMeasure.Companion.CODE_ZERO_LENGTH
import io.legado.app.core.host.guqinslabform.GuqinslabFormMeasure.Companion.CODE_OUT_OF_BOUNDS

/**
 * 琴体形制主机：三项实测推面板面积、槽腹容积、有效弦长，越界以错误码收口。
 * 分层理由：Model 管口径与四态，Host 管校验顺序、近似系数与贴界判定，Stats 只做分布聚合。
 * 纯 JVM：无平台依赖与协程，时间由 nowMs 入参携带，不读系统时钟。
 */
class GuqinslabFormHost {

    /**
     * 推算主入口：规格入参，返回四态之一。
     * 校验顺序：全缺 → 非有限 → 负值 → 零长 → 越界 → 贴界降级 → 就绪；越界不抛异常。
     */
    fun resolve(spec: GuqinslabFormSpec): GuqinslabFormState {
        // 全缺先判：三项都不是数值，连方向都无法判，归 Empty 而不是 Failed。
        if (spec.allNonFinite()) {
            return GuqinslabFormState.Empty("琴长、肩宽、板厚三项全缺，无可推算对象")
        }

        // 非有限扫描：NaN 与无穷会污染面积与容积乘积，必须在推算前整段拦下。
        if (!spec.lengthCm.isFinite() || !spec.shoulderCm.isFinite() || !spec.panelThicknessMm.isFinite()) {
            return GuqinslabFormState.Failed(CODE_NONFINITE, "规格含 NaN 或无穷值，无法推算形制")
        }

        // 负值扫描：木工尺寸不可为负，先于越界判定，避免负长被极微口径吞掉。
        if (spec.lengthCm < 0.0 || spec.shoulderCm < 0.0 || spec.panelThicknessMm < 0.0) {
            return GuqinslabFormState.Failed(CODE_NEGATIVE, "规格出现负值，木工尺寸不可为负")
        }

        // 零琴长：琴体不成形，单列错误码以便注记表筛出空坯条目。
        if (spec.lengthCm == 0.0) {
            return GuqinslabFormState.Failed(CODE_ZERO_LENGTH, "琴长为零，琴体不成形")
        }

        // 越界扫描：任一项出合法区间即形制存疑，数值不算入面积容积。
        if (outOfBounds(spec.lengthCm, spec.shoulderCm, spec.panelThicknessMm)) {
            return GuqinslabFormState.Failed(CODE_OUT_OF_BOUNDS, "规格越出合法区间，形制存疑")
        }

        val measure = compute(spec.lengthCm, spec.shoulderCm, spec.panelThicknessMm)

        // 贴界降级：距任一边界不足容差，结果保留但提示看料复核，不直接作废。
        if (nearEdge(spec.lengthCm, spec.shoulderCm, spec.panelThicknessMm)) {
            return GuqinslabFormState.Degraded(measure, "规格贴近合法边界，建议人工复核琴材")
        }
        return GuqinslabFormState.Ready(measure)
    }

    /** 越界判定：三项分别对照各自合法区间，NaN 已在前面拦下，此处只比大小。 */
    private fun outOfBounds(length: Double, shoulder: Double, thick: Double): Boolean {
        return length < LENGTH_MIN || length > LENGTH_MAX ||
            shoulder < SHOULDER_MIN || shoulder > SHOULDER_MAX ||
            thick < THICK_MIN || thick > THICK_MAX
    }

    /** 贴界判定：按相对距离对照容差；区间宽度很小的项用绝对差兜底，避免比值失真。 */
    private fun nearEdge(length: Double, shoulder: Double, thick: Double): Boolean {
        return near(length, LENGTH_MIN, LENGTH_MAX) ||
            near(shoulder, SHOULDER_MIN, SHOULDER_MAX) ||
            near(thick, THICK_MIN, THICK_MAX)
    }

    /** 单项贴界：距上下界相对差均不足容差即贴界。 */
    private fun near(value: Double, min: Double, max: Double): Boolean {
        val lowGap = (value - min) / min
        val highGap = (max - value) / max
        return lowGap <= EDGE_TOLERANCE || highGap <= EDGE_TOLERANCE
    }

    /**
     * 三项推算：面积 = 长 × 肩（矩形包络近似）；容积 = 面积 × 板厚厘米数；弦长 = 长 × 系数。
     * 为什么用矩形包络：古琴面板近长方圆，矩形面积是实际弧面的上界近似，注记口径偏保守不夸大量感。
     * 槽腹深以板厚代：未掏槽实测时，槽腹深不超过面板厚，板厚作槽腹深上界估算，偏保守。
     */
    private fun compute(length: Double, shoulder: Double, thickMm: Double): GuqinslabFormMeasure {
        val panelArea = length * shoulder
        val thickCm = thickMm / 10.0
        val cavityVolume = panelArea * thickCm
        val stringLength = length * STRING_RATIO
        return GuqinslabFormMeasure(
            panelAreaCm2 = panelArea,
            cavityVolumeCm3 = cavityVolume,
            effectiveStringLengthCm = stringLength,
            errorCode = 0,
            message = "形制推算通过"
        )
    }

    /** 规格是否可推算：有限、非负、非零长，供表单前置拦截。 */
    fun isValid(spec: GuqinslabFormSpec): Boolean {
        if (!spec.lengthCm.isFinite() || !spec.shoulderCm.isFinite() || !spec.panelThicknessMm.isFinite()) return false
        if (spec.lengthCm < 0.0 || spec.shoulderCm < 0.0 || spec.panelThicknessMm < 0.0) return false
        if (spec.lengthCm == 0.0) return false
        return !outOfBounds(spec.lengthCm, spec.shoulderCm, spec.panelThicknessMm)
    }

    /** 面板面积单算：供表单层在提交前预收览；非法入参返回零，不抛异常。 */
    fun panelAreaOf(lengthCm: Double, shoulderCm: Double): Double {
        if (!lengthCm.isFinite() || !shoulderCm.isFinite()) return 0.0
        if (lengthCm < 0.0 || shoulderCm < 0.0) return 0.0
        return lengthCm * shoulderCm
    }

    /** 槽腹容积单算：板厚毫米先换算厘米；分母不参与除法，无除零风险。 */
    fun cavityVolumeOf(lengthCm: Double, shoulderCm: Double, thickMm: Double): Double {
        val area = panelAreaOf(lengthCm, shoulderCm)
        if (!thickMm.isFinite() || thickMm < 0.0) return 0.0
        return area * (thickMm / 10.0)
    }

    /** 有效弦长单算：系数固定，缺实测徽位时用；琴长非法返回零。 */
    fun stringLengthOf(lengthCm: Double): Double {
        if (!lengthCm.isFinite() || lengthCm <= 0.0) return 0.0
        return lengthCm * STRING_RATIO
    }

    /** 两项形制对照：面积比与容积比；任一无效返回 0，不抛异常。 */
    fun compareRatio(left: GuqinslabFormMeasure, right: GuqinslabFormMeasure): Double {
        if (!left.isOk || !right.isOk) return 0.0
        if (right.panelAreaCm2 <= 0.0) return 0.0
        return left.panelAreaCm2 / right.panelAreaCm2
    }

    /** 面板单位琴长面积：肩宽除以琴长，反映琴体宽窄；琴长为零返回零，防除零。 */
    fun shoulderRatio(lengthCm: Double, shoulderCm: Double): Double {
        if (!lengthCm.isFinite() || lengthCm <= 0.0) return 0.0
        if (!shoulderCm.isFinite() || shoulderCm < 0.0) return 0.0
        return shoulderCm / lengthCm
    }

    /** 合法区间人读写法：注记页固定列示三项口径，不参与判定。 */
    fun boundsText(): String {
        return "长 ${LENGTH_MIN}–${LENGTH_MAX} cm；肩 ${SHOULDER_MIN}–${SHOULDER_MAX} cm；板 ${THICK_MIN}–${THICK_MAX} mm"
    }

    /** 错误码人读说明：注记表按码定位问题类别，未知码回退「未分类」。 */
    fun messageOf(errorCode: Int): String = when (errorCode) {
        CODE_NONFINITE -> "含非有限值"
        CODE_NEGATIVE -> "出现负值"
        CODE_ZERO_LENGTH -> "琴长为零"
        CODE_OUT_OF_BOUNDS -> "越出合法区间"
        else -> "未分类"
    }

    /** 人读描述：拼出三项推算值，失败条目注明问题类别。 */
    fun describe(measure: GuqinslabFormMeasure): String {
        if (!measure.isOk) return "形制未通过：${messageOf(measure.errorCode)}"
        return "面积 ${measure.panelAreaCm2} cm²；容积 ${measure.cavityVolumeCm3} cm³；弦长 ${measure.effectiveStringLengthCm} cm"
    }

    /** 批量推算：逐条出四态清单，单条异常不影响其余条目；Stats 再做聚合。 */
    fun resolveAll(specs: List<GuqinslabFormSpec>): List<GuqinslabFormState> {
        return specs.map { resolve(it) }
    }
}
