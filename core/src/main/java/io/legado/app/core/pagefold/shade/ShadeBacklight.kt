package io.legado.app.core.pagefold.shade

/** 折面朝向：迎光面 / 背光面 / 朝向不明。 */
enum class ShadeSide {
    FRONT,
    BACK,
    UNKNOWN,
}

/**
 * 背光压暗回执。
 *
 * @property light 压暗后的亮度系数；非法入参记 0
 * @property suppressed 背光侧是否被实际压暗（朝向 BACK 且压暗强度 >0）
 * @property strengthClamped 压暗强度越出 [0,1]、已被夹回
 * @property valid 亮度与压暗强度是否成立；false 时结果不可用
 */
data class BacklightResult(
    val light: Double,
    val suppressed: Boolean,
    val strengthClamped: Boolean,
    val valid: Boolean,
)

/**
 * 背光侧压暗：迎光面保持原色，背光面按强度乘衰减系数。
 *
 * 〔为什么需要本件〕同一张折面，背对光源的一侧若仍按原色绘制会平掉体积感；本件只做
 * 单侧乘算，不推算光源方位、不改梯度端点。朝向由上层按折面法线与光源方向给出。
 *
 * 〔规则〕
 * - 亮度或强度非有限：[valid]=false，亮度记 0（脏值不参与乘算）。
 * - 强度 <0 或 >1：夹到 [0,1] 并标 [strengthClamped]（强度是比例，不能反向提亮
 *   也不能超过全压暗）。
 * - 仅 [ShadeSide.BACK] 乘 (1−strength)；FRONT / UNKNOWN 原样保留，不误伤迎光面。
 *
 * 〔纯度承诺〕纯函数；无 IO、无 clock、无随机。
 */
object ShadeBacklight {

    /** 压暗强度下限：不压暗。 */
    const val STRENGTH_MIN: Double = 0.0

    /** 压暗强度上限：全压暗到 0。 */
    const val STRENGTH_MAX: Double = 1.0

    /**
     * 按朝向施加背光压暗。
     *
     * @param light 原亮度系数
     * @param side 折面朝向
     * @param strength 压暗强度 ∈[0,1]
     */
    fun apply(light: Double, side: ShadeSide, strength: Double): BacklightResult {
        if (!light.isFinite() || !strength.isFinite()) {
            return BacklightResult(light = 0.0, suppressed = false, strengthClamped = false, valid = false)
        }
        val strengthClamped = strength < STRENGTH_MIN || strength > STRENGTH_MAX
        val s = strength.coerceIn(STRENGTH_MIN, STRENGTH_MAX)
        if (side == ShadeSide.BACK) {
            val darkened = light * (1.0 - s)
            return BacklightResult(
                light = darkened,
                suppressed = s > 0.0,
                strengthClamped = strengthClamped,
                valid = true,
            )
        }
        // 迎光面与朝向不明：不压暗；UNKNOWN 不误判为背光，避免暗错面。
        return BacklightResult(
            light = light,
            suppressed = false,
            strengthClamped = strengthClamped,
            valid = true,
        )
    }
}
