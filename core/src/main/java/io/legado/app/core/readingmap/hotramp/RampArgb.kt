package io.legado.app.core.readingmap.hotramp

/**
 * ARGB 通道工具：纯 Long 位运算，不依赖 android.graphics.Color。
 *
 * 〔为什么自带位运算〕core 侧禁 android 依赖；色值统一 0xAARRGGBB Long，
 * 通道提取 / 拼装在本件闭环，色阶映射件不接触平台颜色对象。
 */
object RampArgb {

    /** 零值透明色：alpha=0，RGB 全 0；零强度格一律落这个色。 */
    const val TRANSPARENT: Long = 0x00000000L

    /** 单通道 8 位掩码。 */
    private const val CHANNEL_MASK: Long = 0xFFL

    /** 提取 alpha 通道（bits 24..31）。 */
    fun alpha(argb: Long): Int = ((argb ushr 24) and CHANNEL_MASK).toInt()

    /** 提取 red 通道。 */
    fun red(argb: Long): Int = ((argb ushr 16) and CHANNEL_MASK).toInt()

    /** 提取 green 通道。 */
    fun green(argb: Long): Int = ((argb ushr 8) and CHANNEL_MASK).toInt()

    /** 提取 blue 通道。 */
    fun blue(argb: Long): Int = (argb and CHANNEL_MASK).toInt()

    /** 通道值钳 0..255 后拼回 0xAARRGGBB；越界分量不串相邻位。 */
    fun build(a: Int, r: Int, g: Int, b: Int): Long {
        val aa = a.coerceIn(0, 255)
        val rr = r.coerceIn(0, 255)
        val gg = g.coerceIn(0, 255)
        val bb = b.coerceIn(0, 255)
        return ((aa.toLong() and CHANNEL_MASK) shl 24) or
            ((rr.toLong() and CHANNEL_MASK) shl 16) or
            ((gg.toLong() and CHANNEL_MASK) shl 8) or
            (bb.toLong() and CHANNEL_MASK)
    }
}
