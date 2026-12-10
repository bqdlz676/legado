package io.legado.app.core.host.junkform

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// 型线计算宿主：吃船长/宽/吃水，吐长宽比、方形系数、稳性指数。
// 适用条件：常规排水型单体船；滑艇、双体、潜艇不在本估算口径内。
class JunkFormHost {

    // 主入口：先做脏值与物理合法性校验，再算型线指标；任何一步失败都返回 Failure，不抛异常。
    // 为什么校验与估算收口在本方法：型线比值与稳性指数只随本入口推算，外部不就地改采样三要素，
    // 保证同一采样重复落档结论一致，非常规船型返错误码而不硬算型线。
    fun analyze(sample: HullSample): JunkFormResult {
        val l = sample.length
        val b = sample.beam
        val t = sample.draft

        // NaN 先挡：NaN 参与比较恒为 false，若不前置拦截会漏到除法里静默传播。
        if (l.isNaN() || b.isNaN() || t.isNaN()) {
            return JunkFormResult.Failure(JunkFormError.E_NAN, "型线尺寸含 NaN")
        }
        // 无穷大属于上游数据错误，单独成码，便于注记层区分脏值与越界。
        if (l.isInfinite() || b.isInfinite() || t.isInfinite()) {
            return JunkFormResult.Failure(JunkFormError.E_INF, "型线尺寸含无穷大")
        }
        // 尺寸必须为正：零或负值构不成物理船型，先于比值校验挡下。
        if (l <= 0.0 || b <= 0.0) {
            return JunkFormResult.Failure(JunkFormError.E_NONPOS, "船长或船宽非正")
        }
        if (t == 0.0) {
            return JunkFormResult.Failure(JunkFormError.E_DRAFT_ZERO, "吃水为零，稳性公式退化")
        }
        if (t < 0.0) {
            return JunkFormResult.Failure(JunkFormError.E_NONPOS, "吃水为负")
        }

        val aspect = l / b
        val btRatio = b / t

        // 常规排水型船的长宽比落在 2–14、宽吃水比落在 1.5–10；
        // 越界说明采样不是常规船型，估算口径不再适用，返错误码而不是硬算。
        if (aspect < LB_MIN || aspect > LB_MAX) {
            return JunkFormResult.Failure(JunkFormError.E_RANGE, "长宽比越出常规区间")
        }
        if (btRatio < BT_MIN || btRatio > BT_MAX) {
            return JunkFormResult.Failure(JunkFormError.E_RANGE, "宽吃水比越出常规区间")
        }

        val cb = blockCoefficient(aspect, btRatio)
        val stability = stabilityIndex(b, t, cb)

        // 初稳心高非正意味着小倾角即翻覆，单列失稳码，注记层不绘稳性标号。
        if (stability <= DEGENERATE_EPS) {
            return JunkFormResult.Failure(JunkFormError.E_DEGENERATE, "估算稳心高非正，船型失稳")
        }

        return JunkFormResult.Success(JunkFormSuccess(aspect, cb, stability))
    }

    // 方形系数经验估算：Cb ≈ 0.38 + 0.04·(B/T) − 0.006·(L/B)。
    // 依据：宽吃水比越大船体越肥硕、Cb 越高；长宽比越大船体越瘦长、Cb 越低。
    // 适用条件：常规排水型船的注记分档，不替代船模试验池实测排水体积。
    private fun blockCoefficient(aspect: Double, btRatio: Double): Double {
        val raw = 0.38 + 0.04 * btRatio - 0.006 * aspect
        return clamp(raw, CB_MIN, CB_MAX)
    }

    // 稳性指数：先估浮心高 KB、横稳心半径 BM、重心高 KG，再取归一化初稳心高 GM/T。
    // KB ≈ T·(0.5 + 0.18·Cb)：肥船体浮心略偏下，瘦船体浮心略偏上。
    // BM ≈ B²/(12·T·Cb)：矩形水线面近似，横稳心半径随船宽平方增长。
    // KG ≈ 0.62·T：重心高经验取值，舱面甲板与货载未细分，仅作相对比较。
    private fun stabilityIndex(beam: Double, draft: Double, cb: Double): Double {
        val kb = draft * (0.5 + 0.18 * cb)
        val bm = beam * beam / (12.0 * draft * cb)
        val kg = 0.62 * draft
        val gm = bm - (kg - kb)
        return clamp(gm / draft, 0.0, STAB_MAX)
    }

    // 钳制到闭区间：浮点误差可能让比值微越界，钳制后注记分档不会误判。
    private fun clamp(value: Double, lo: Double, hi: Double): Double {
        return min(max(value, lo), hi)
    }

    // 是否稳性充足：稳性指数达到阈值即绘稳性标号，供注记层直接判断。
    fun isStable(success: JunkFormSuccess): Boolean {
        return success.stabilityIndex >= STABLE_MIN
    }

    // 一句话描述：把三项指标拼成中文短语，供侧栏摘要直接展示。
    fun describe(success: JunkFormSuccess): String {
        return "长宽比 %.2f，方形系数 %.2f，稳性指数 %.2f".format(
            success.aspectRatio, success.blockCoefficient, success.stabilityIndex
        )
    }

    // 水线面系数估算：水线面积占船长乘船宽矩形的比例，肥短船偏高、瘦长船偏低。
    // 口径为经验近似，只用于注记层型线风格判断，不替代型船水线面实测。
    fun waterplaneCoefficient(success: JunkFormSuccess): Double {
        val raw = 0.70 + 0.02 * (success.blockCoefficient - 0.5)
        return clamp(raw, WP_MIN, WP_MAX)
    }

    // 排水体积估算：V ≈ L·B·T·Cb，单位立方米。
    // 为什么用方形系数反推体积：本包只收三要素，没有型船排水量记录，
    // 用经验 Cb 估出的体积仅作船队间相对比较，不能当载货吨位台账。
    fun displacementEstimate(sample: HullSample, success: JunkFormSuccess): Double {
        val raw = sample.length * sample.beam * sample.draft * success.blockCoefficient
        return if (raw.isNaN() || raw.isInfinite() || raw < 0.0) 0.0 else raw
    }

    // 船型肥瘦档：直接复用长宽比落档，注记层据此选型线标号。
    fun hullClass(success: JunkFormSuccess): HullClass {
        return HullClass.of(success.aspectRatio)
    }

    // 稳性裕度：稳性指数高出充足阈值的余量，裕度越大抗风浪空间越足。
    // 为负说明刚过失稳线，注记层应提示减载或压舱。
    fun stabilityMargin(success: JunkFormSuccess): Double {
        return success.stabilityIndex - STABLE_MIN
    }

    // 吃宽比：吃水占船宽比例，过高说明船宽偏小、横稳性储备不足。
    // 适用条件：常规排水型船；浅吃水平底船该比值偏小，不在此结论内。
    fun draftBeamRatio(sample: HullSample): Double {
        if (sample.beam <= 0.0) return 0.0
        return clamp(sample.draft / sample.beam, 0.0, 1.0)
    }

    // 量级标记：在合法性校验之外单独识别极巨与极微，供兜底层分流。
    // 为什么与错误码分开：量级异常未必非法，可能只是待核查单位，需要保留观察值。
    fun magnitudeOf(sample: HullSample): HullMagnitude {
        if (sample.length.isNaN() || sample.beam.isNaN() || sample.draft.isNaN()) {
            return HullMagnitude.TINY
        }
        if (abs(sample.length) > HUGE_MAG || abs(sample.beam) > HUGE_MAG || abs(sample.draft) > HUGE_MAG) {
            return HullMagnitude.HUGE
        }
        if (abs(sample.length) < TINY_MAG || abs(sample.beam) < TINY_MAG || abs(sample.draft) < TINY_MAG) {
            return HullMagnitude.TINY
        }
        return HullMagnitude.NORMAL
    }

    // 型线是否宽浅：宽吃水比超过阈值视为宽浅型，横稳性好但耐波性差。
    fun isShallowWide(success: JunkFormSuccess, sample: HullSample): Boolean {
        if (sample.draft <= 0.0) return false
        return sample.beam / sample.draft > SHALLOW_WIDE_BT
    }

    companion object {
        const val LB_MIN = 2.0
        const val LB_MAX = 14.0
        const val BT_MIN = 1.5
        const val BT_MAX = 10.0
        private const val CB_MIN = 0.30
        private const val CB_MAX = 0.95
        private const val STAB_MAX = 2.0
        private const val STABLE_MIN = 0.15
        private const val DEGENERATE_EPS = 1e-12
        private const val WP_MIN = 0.60
        private const val WP_MAX = 0.90
        private const val HUGE_MAG = 1.0e6
        private const val TINY_MAG = 1.0e-6
        private const val SHALLOW_WIDE_BT = 6.0
    }
}
