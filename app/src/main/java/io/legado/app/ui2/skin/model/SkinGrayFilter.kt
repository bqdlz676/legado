package io.legado.app.ui2.skin.model

import kotlin.math.roundToInt

/**
 * 墨水屏「黑白灰配色」灰度化纯函数（偏好键 `enableMangaGray` 的色板生效链路）。
 *
 * 〔亮度口径〕按 Rec.709 感知亮度加权：Y = 0.2126·R + 0.7152·G + 0.0722·B
 * （sRGB 0–255 空间），不是三通道简单取平均；绿通道权重最高、红次之、蓝最低。
 *
 * 〔层次保留〕灰度是亮度轴上的保序映射：原亮的仍亮、原暗的仍暗，墨阶 / 纸面 / 文字三阶的
 * 明暗层次与对比关系不会被压成一块平灰；亮色皮肤与暗色皮肤走同一套规则，各自成立。
 *
 * 〔通道口径〕输出三通道等值（R = G = B = Y）；alpha 原样保留。全透明槽（alpha = 0）视为
 * 未赋值，原样透传，不替它猜一个灰。通道全部来自 0–255 整数、权重为常数，结果有限，
 * 不出 NaN / ±Infinity；回包前再钳一次 0..255，杜绝越界通道串位。
 *
 * 〔纯度〕本对象零 Compose / Android 依赖，不读时钟、不持可变状态、不碰偏好；同一份输入
 * 两次灰度化逐项相等，可直接在普通 JVM 单测里断言。偏好开关的读取归接线层
 * （`io.legado.app.ui2.skin.compose.SkinProvider`），本件只出数值。
 */
object SkinGrayFilter {

    /** Rec.709 红通道权重。 */
    private const val WEIGHT_RED: Double = 0.2126

    /** Rec.709 绿通道权重。 */
    private const val WEIGHT_GREEN: Double = 0.7152

    /** Rec.709 蓝通道权重。 */
    private const val WEIGHT_BLUE: Double = 0.0722

    /**
     * 灰度化一整张色板：逐槽映射，槽位数量 / 名称 / 顺序不变。
     *
     * @return 灰度后的新 [SkinPalette]；原色板不被修改。
     */
    fun gray(palette: SkinPalette): SkinPalette = SkinPalette(
        ink1 = grayArgb(palette.ink1),
        ink2 = grayArgb(palette.ink2),
        ink3 = grayArgb(palette.ink3),
        ink4 = grayArgb(palette.ink4),
        ink5 = grayArgb(palette.ink5),
        gold1 = grayArgb(palette.gold1),
        gold2 = grayArgb(palette.gold2),
        gold3 = grayArgb(palette.gold3),
        paperBase = grayArgb(palette.paperBase),
        paperRaised = grayArgb(palette.paperRaised),
        paperSunken = grayArgb(palette.paperSunken),
        surfaceOverlay = grayArgb(palette.surfaceOverlay),
        strokeHairline = grayArgb(palette.strokeHairline),
        strokeStrong = grayArgb(palette.strokeStrong),
        textPrimary = grayArgb(palette.textPrimary),
        textSecondary = grayArgb(palette.textSecondary),
        textTertiary = grayArgb(palette.textTertiary),
        accent = grayArgb(palette.accent),
        warn = grayArgb(palette.warn),
        success = grayArgb(palette.success),
        info = grayArgb(palette.info),
        scrim = grayArgb(palette.scrim),
        glowWarm = grayArgb(palette.glowWarm),
        glowCool = grayArgb(palette.glowCool),
        particleInk = grayArgb(palette.particleInk),
        particleGold = grayArgb(palette.particleGold),
    )

    /**
     * 单枚 ARGB 灰度化：alpha 原样保留；透明槽透传；其余按 Rec.709 加权亮度取等值灰。
     */
    private fun grayArgb(argb: Long): Long {
        val masked = argb and 0xFFFFFFFFL
        val alpha = ((masked ushr 24) and 0xFFL).toInt()
        if (alpha == 0) return masked

        val r = ((masked ushr 16) and 0xFFL).toDouble()
        val g = ((masked ushr 8) and 0xFFL).toDouble()
        val b = (masked and 0xFFL).toDouble()
        val luma = (WEIGHT_RED * r + WEIGHT_GREEN * g + WEIGHT_BLUE * b)
            .roundToInt()
            .coerceIn(0, 255)
        return pack(alpha, luma, luma, luma)
    }

    /** 四通道拼回 0xAARRGGBB Long；每通道先钳 0..255 再移位，越界不串相邻通道。 */
    private fun pack(alpha: Int, red: Int, green: Int, blue: Int): Long {
        val a = alpha.coerceIn(0, 255).toLong()
        val r = red.coerceIn(0, 255).toLong()
        val g = green.coerceIn(0, 255).toLong()
        val b = blue.coerceIn(0, 255).toLong()
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}
