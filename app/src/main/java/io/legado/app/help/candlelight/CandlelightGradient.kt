package io.legado.app.help.candlelight

import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * 阅读页烛光渐变参数内核（纯 JVM，零 Android / Compose 依赖，可在单元测试手算对账）。
 *
 * 规格来源：
 *  - `docs/落文-规格切片/切片-09-阅读页竖排.md:7`：「左上角暖光渐变（模拟烛光 2800K），
 *    左上方微暖微亮，右下角略暗」；
 *  - `docs/锚点/Q334-B4阅读页任务书.md:35` 参数表：「烛光渐变 | 左上暖光 2800K，
 *    左上微暖微亮、右下略暗」；
 *  - `docs/锚点/B4-阅读页-引擎定界.md:16`：「:229：烛光氛围层拆 Compose 特效」。
 *
 * 计算口径：
 *  - 光源位置（px）按视图宽高归一化到 [0,1]，越界钳制；
 *  - 四角亮度按光源到角点的归一化距离衰减，叠加量随强度参数线性缩放；
 *  - 径向半径 = 强度 × 基准半径（归一化对角线比例），钳制 [0,1]；
 *  - 关闭（enabled = false）直接返回恒等参数：四角全 1、半径 0，叠加层不画任何东西；
 *  - 非法输入（NaN / 无穷大 / 非正宽高 / 越界强度）就地降级为安全缺省，不抛异常。
 *
 * 本内核只出层参数，不碰排版 / 翻页 / 字体链；可视化由 Compose 叠加层消费 [Params]。
 */
object CandlelightGradient {

    /** 强度缺省档（0..1 归一化）；坏值 / 缺记录回落此档。 */
    const val DEFAULT_INTENSITY: Float = 0.6f

    /** 强度缺省档位（百分制 0..100）；SP 读取缺省回落此值，÷100 交内核归一化。 */
    const val DEFAULT_INTENSITY_PERCENT: Int = 60

    /** 角点衰减幅度：光源对角角点的亮度下限 = 1 - [CORNER_FALLOFF]。 */
    const val CORNER_FALLOFF: Float = 0.55f

    /** 基准径向半径（归一化对角线比例）；强度线性缩放后的上限。 */
    const val BASE_RADIUS: Float = 1.0f

    /** 归一化坐标空间下的对角线长度 sqrt(2)：角距上限分母。 */
    private val DIAGONAL: Float = sqrt(2f)

    /**
     * 烛光渐变层参数（归一化坐标，0..1）。
     *
     * @param enabled 开关；false 为恒等参数，叠加层无叠加。
     * @param sourceX 光源归一化 x（0 = 左缘，1 = 右缘）。
     * @param sourceY 光源归一化 y（0 = 上缘，1 = 下缘）。
     * @param topLeft 左上角亮度 0..1。
     * @param topRight 右上角亮度 0..1。
     * @param bottomLeft 左下角亮度 0..1。
     * @param bottomRight 右下角亮度 0..1。
     * @param radius 径向半径（归一化对角线比例）0..1。
     * @param intensity 强度回显 0..1（输入钳制 / 降级后的值）。
     */
    data class Params(
        val enabled: Boolean,
        val sourceX: Float,
        val sourceY: Float,
        val topLeft: Float,
        val topRight: Float,
        val bottomLeft: Float,
        val bottomRight: Float,
        val radius: Float,
        val intensity: Float,
    ) {
        companion object {
            /** 恒等参数：四角全 1、半径 0、光源归左上，叠加层不画任何东西。 */
            val Identity: Params = Params(
                enabled = false,
                sourceX = 0f,
                sourceY = 0f,
                topLeft = 1f,
                topRight = 1f,
                bottomLeft = 1f,
                bottomRight = 1f,
                radius = 0f,
                intensity = 1f,
            )
        }
    }

    /**
     * 计算层参数。
     *
     * @param sourceX 光源 x（px，视图坐标系）；NaN / 无穷大回落 0。
     * @param sourceY 光源 y（px，视图坐标系）；NaN / 无穷大回落 0。
     * @param widthPx 视图宽（px）；非正 / 非有限回落 1，避免除零。
     * @param heightPx 视图高（px）；非正 / 非有限回落 1，避免除零。
     * @param intensity 强度 0..1；越界钳制，NaN / 无穷大回落 [DEFAULT_INTENSITY]。
     * @param enabled 开关；false 直接返回 [Params.Identity]，其余入参不参与计算。
     */
    fun compute(
        sourceX: Float,
        sourceY: Float,
        widthPx: Float,
        heightPx: Float,
        intensity: Float,
        enabled: Boolean,
    ): Params {
        if (!enabled) return Params.Identity

        val width = if (widthPx.isFinite() && widthPx > 0f) widthPx else 1f
        val height = if (heightPx.isFinite() && heightPx > 0f) heightPx else 1f
        val sx = if (sourceX.isFinite()) sourceX else 0f
        val sy = if (sourceY.isFinite()) sourceY else 0f
        val nx = (sx / width).coerceIn(0f, 1f)
        val ny = (sy / height).coerceIn(0f, 1f)
        val i = if (intensity.isFinite()) intensity.coerceIn(0f, 1f) else DEFAULT_INTENSITY

        val tl = cornerBrightness(nx, ny, 0f, 0f, i)
        val tr = cornerBrightness(nx, ny, 1f, 0f, i)
        val bl = cornerBrightness(nx, ny, 0f, 1f, i)
        val br = cornerBrightness(nx, ny, 1f, 1f, i)
        val radius = (i * BASE_RADIUS).coerceIn(0f, 1f)

        return Params(
            enabled = true,
            sourceX = nx,
            sourceY = ny,
            topLeft = tl,
            topRight = tr,
            bottomLeft = bl,
            bottomRight = br,
            radius = radius,
            intensity = i,
        )
    }

    /**
     * 单角亮度：归一化角距 d ∈ [0,1]，基础亮度 base = 1 - FALLOFF·d；
     * 强度线性缩放叠加量：b = 1 - (1 - base)·i。i = 0 全亮平光，i = 1 满衰减。
     */
    private fun cornerBrightness(
        nx: Float,
        ny: Float,
        cx: Float,
        cy: Float,
        intensity: Float,
    ): Float {
        val d = hypot(nx - cx, ny - cy) / DIAGONAL
        val base = 1f - CORNER_FALLOFF * d.coerceIn(0f, 1f)
        return (1f - (1f - base) * intensity).coerceIn(0f, 1f)
    }
}
