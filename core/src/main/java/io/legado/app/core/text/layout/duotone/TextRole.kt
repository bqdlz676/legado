package io.legado.app.core.text.layout.duotone

/**
 * 多层文字的角色与墨色基调。
 *
 * 〔角色口径〕古籍同页叠有多类文字：正文为经，注文为传疏，批点为朱笔圈点，
 * 著录为卷端题名出处，校记为校勘异同，引文为摘引他书；CUSTOM 留给排版层自定角色。
 * 本件只做角色与基调的归类，不落任何绘制。
 */
enum class TextRole {
    /** 正文：经文 / 原文，最基底的一层。 */
    BODY,

    /** 注文：传、疏、笺、注一类随文解释。 */
    NOTE,

    /** 批点：朱笔圈点、眉批、夹批。 */
    ANNOTATION,

    /** 著录：卷端题名、作者、版本出处等题记。 */
    PROVENANCE,

    /** 校记：校勘记、异文校语。 */
    COLLATION,

    /** 引文：摘引他书、诗句成段。 */
    QUOTE,

    /** 自定义：排版层扩展角色，色表未定义时回落正文。 */
    CUSTOM,
}

/**
 * 墨色基调：墨、朱、青、黛四色为本套印体系的族，[CUSTOM] 携带自定义 argb。
 *
 * 〔族口径〕基调只分族，具体明暗由色表与对比度复核决定；自定义基调不进任何默认族。
 */
enum class Tone {
    /** 墨：近黑，正文主色。 */
    INK,

    /** 朱：朱砂红，批点主色。 */
    CINNABAR,

    /** 青：青灰蓝，注文 / 引文主色。 */
    CYAN,

    /** 黛：深紫灰，著录题记主色。 */
    DAI,

    /** 自定义：显式携带 argb，不归属上述任何一族。 */
    CUSTOM,
}

/**
 * 不依赖绘图库的 ARGB 颜色值：按 0xAARRGGBB 打包进 [value]，线性通道运算在本包内自给。
 *
 * 〔打包口径〕alpha 在最高字节；取通道时右移并掩 0xFF，避免 Long 符号位干扰。
 */
@JvmInline
value class Argb(val value: Long) {

    val alpha: Int get() = ((value ushr 24) and 0xFFL).toInt()
    val red: Int get() = ((value ushr 16) and 0xFFL).toInt()
    val green: Int get() = ((value ushr 8) and 0xFFL).toInt()
    val blue: Int get() = (value and 0xFFL).toInt()

    companion object {
        /** 打包四通道；各通道先钳到 [0,255]，防越界污染高位字节。 */
        fun pack(alpha: Int, red: Int, green: Int, blue: Int): Argb {
            val a = alpha.coerceIn(0, 255).toLong()
            val r = red.coerceIn(0, 255).toLong()
            val g = green.coerceIn(0, 255).toLong()
            val b = blue.coerceIn(0, 255).toLong()
            return Argb((a shl 24) or (r shl 16) or (g shl 8) or b)
        }

        /** 不透明色：alpha 恒为 255。 */
        fun opaque(red: Int, green: Int, blue: Int): Argb = pack(255, red, green, blue)

        /** 纯黑端点。 */
        val BLACK: Argb = opaque(0, 0, 0)

        /** 纯白端点。 */
        val WHITE: Argb = opaque(255, 255, 255)
    }
}

/**
 * 一个角色落到的具体颜色：基调族 + 实际 argb。
 *
 * @property tone 基调族；[Tone.CUSTOM] 时 [argb] 为自定义值。
 * @property argb 实际颜色，对比度复核与叠加都以它为准。
 */
data class RoleColor(val tone: Tone, val argb: Argb) {
    companion object {
        /** 构造自定义基调色。 */
        fun custom(argb: Argb): RoleColor = RoleColor(Tone.CUSTOM, argb)
    }
}
