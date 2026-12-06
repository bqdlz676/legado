package io.legado.app.core.skin.material

/**
 * 暖金辉光参数：半径 / 强度 / 衰减档。
 *
 * 为什么三档独立：半径管扩散范围，强度管峰值亮度，衰减管由内向外的收窄速度；渲染层按这三枚
 * 整数档叠辉光，core 不读绘图 API。衰减越大收束越快、光晕越紧；三枚值都经 [normalized] 钳档。
 *
 * @property radius 辉光半径档（dp 语义）；0 = 无辉光。
 * @property intensity 峰值强度档 0..255；对应 alpha / 亮度语义。
 * @property decay 衰减档 0..100；0 = 均匀铺满半径，100 = 紧贴核心快速收窄。
 */
data class GlowParams(
    val radius: Int,
    val intensity: Int,
    val decay: Int,
) {

    /** 合法区间收束：半径 0..64、强度 0..255、衰减 0..100；越界按最近档钳回。 */
    fun normalized(): GlowParams = copy(
        radius = radius.coerceIn(0, MAX_RADIUS),
        intensity = intensity.coerceIn(0, 255),
        decay = decay.coerceIn(0, MAX_DECAY),
    )

    companion object {
        /** 半径上限档；超大半径辉光像素填充重，钳回上限保帧率。 */
        const val MAX_RADIUS: Int = 64

        /** 衰减上限档；超过无实际意义，钳回 100。 */
        const val MAX_DECAY: Int = 100

        /** 柔档：小半径、弱强度、缓衰减；粒子 / 细描边点题用。 */
        val TIER_SOFT: GlowParams = GlowParams(8, 120, 30)

        /** 中档：标准暖金辉光，主按钮 / 选中态用。 */
        val TIER_MEDIUM: GlowParams = GlowParams(16, 180, 45)

        /** 强档：大半径、高强度、快衰减；启动 / 关键强调镜头用。 */
        val TIER_STRONG: GlowParams = GlowParams(28, 230, 60)
    }
}
