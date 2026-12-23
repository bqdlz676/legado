package io.legado.app.core.skin.color

/**
 * 0xAARRGGBB 的 [Long] 包装：通道拆解 / 拼回 / 透明档判定。
 *
 * 为什么用 Long 而不是平台 Color：core 是纯 JVM 层，不引 android.graphics.Color 与 Compose Color，
 * 色值在单测、序列化与跨层传递之间只走整数；高位 alpha 与低八位通道都按掩码取，避免负数色值
 * 右移后高位串扰。
 *
 * 通道口径：alpha / red / green / blue 均为 0..255；[value] 保留原始 Long，未做归一化，
 * 调用方读通道一律走本件访问器，不要自行 ushr 拼装。
 */
class ArgbColor private constructor(val value: Long) {

    /** alpha 通道 0..255；0 = 未赋值 / 全透明，255 = 完全不透明。 */
    val alpha: Int get() = ((value ushr 24) and 0xFFL).toInt()

    /** 红通道 0..255。 */
    val red: Int get() = ((value ushr 16) and 0xFFL).toInt()

    /** 绿通道 0..255。 */
    val green: Int get() = ((value ushr 8) and 0xFFL).toInt()

    /** 蓝通道 0..255。 */
    val blue: Int get() = (value and 0xFFL).toInt()

    /** 完全不透明：alpha == 255；不透明底上面板 / 文字可直接按实色叠。 */
    val isOpaque: Boolean get() = alpha == 255

    /** 完全透明：alpha == 0；视为未赋值，派生层必须回落兜底色，不留空槽。 */
    val isTransparent: Boolean get() = alpha == 0

    /** 半透明：0 < alpha < 255；用于描边 / 辉光 / 叠层，渲染层需按 alpha 合成。 */
    val isTranslucent: Boolean get() = alpha in 1..254

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ArgbColor) return false
        return value == other.value
    }

    override fun hashCode(): Int = value.hashCode()

    override fun toString(): String = "ArgbColor(0x${value.toString(16).uppercase()})"

    companion object {
        /** 取通道的唯一入口：入参高位脏位先按四字节掩码清掉，保证通道读数稳定。 */
        fun of(argb: Long): ArgbColor = ArgbColor(argb and 0xFFFFFFFFL)

        /**
         * 四通道拼回 0xAARRGGBB Long；每个通道先钳进 0..255 再移位，
         * 越界通道不会溢出成相邻通道位。
         */
        fun pack(alpha: Int, red: Int, green: Int, blue: Int): Long {
            val a = alpha.coerceIn(0, 255).toLong()
            val r = red.coerceIn(0, 255).toLong()
            val g = green.coerceIn(0, 255).toLong()
            val b = blue.coerceIn(0, 255).toLong()
            return (a shl 24) or (r shl 16) or (g shl 8) or b
        }

        /** 只读通道四元组（alpha, red, green, blue），供批量派生遍历用。 */
        fun channels(argb: Long): Quad {
            val c = of(argb)
            return Quad(c.alpha, c.red, c.green, c.blue)
        }

        /** 通道四元组不可变快照；字段顺序与 [pack] 入参一致。 */
        data class Quad(val alpha: Int, val red: Int, val green: Int, val blue: Int)
    }
}
