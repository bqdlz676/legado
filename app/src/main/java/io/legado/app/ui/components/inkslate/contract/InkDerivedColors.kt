package io.legado.app.ui.components.inkslate.contract

import kotlin.math.roundToInt

/**
 * S-12 画板预设色解析门面（docs/落文-模块契约索引.md §1.3 收口）。
 *
 * 〔口径〕六色 ARGB 单源在 [InkPalette] ↔ [ComponentPalette] 正式 token；本对象只做
 * 预设 ↔ ARGB 双向反查与未知色名回退，运行期不再二次明度偏移——已登记的预设色再压一档
 * 属旧 fallback 就近复用临时口径，收口后废止。
 *
 * 〔复算公式留痕〕墨灰 / 花青 / 藤黄三支 token 的登记出处为 §1.3 明度偏移口径：
 * 比例常数与 [darken] / [lighten] 纯算术公式保留作单测复算对账，不参与运行期取色。
 */
object InkDerivedColors {

    /** 墨灰登记比例：以 text-tertiary 降明度 18%（§1.3，token 复算出处留痕）。 */
    const val INK_GRAY_DARKEN_RATIO: Float = 0.18f

    /** 花青登记比例：以 stone-blue 提明度 6%（§1.3，token 复算出处留痕）。 */
    const val INDIGO_LIGHTEN_RATIO: Float = 0.06f

    /** 藤黄登记比例：以 brand-copper 提明度 12%（§1.3，token 复算出处留痕）。 */
    const val GAMBOGE_LIGHTEN_RATIO: Float = 0.12f

    /** 墨灰预设收口色（转发 [InkPalette.INK_GRAY] 已登记 token）。 */
    val inkGray: Long = InkPalette.INK_GRAY.token

    /** 花青预设收口色（转发 [InkPalette.INDIGO] 已登记 token）。 */
    val indigo: Long = InkPalette.INDIGO.token

    /** 藤黄预设收口色（转发 [InkPalette.GAMBOGE] 已登记 token）。 */
    val gamboge: Long = InkPalette.GAMBOGE.token

    /**
     * 取某预设收口后的实际 ARGB：六色一律直取其 token；渲染与模型只允许经此函数取色，
     * 不再另建色表。
     */
    fun resolvedColor(preset: InkPalette): Long = preset.token

    /** 按收口后 ARGB 反查预设；未命中返回 null（模型自检六色白名单用）。 */
    fun presetOfArgb(argb: Long): InkPalette? =
        InkPalette.entries.firstOrNull { resolvedColor(it) == argb }

    /**
     * 降明度纯算术：每通道向 0 收拢 ratio 比例；alpha 高位字节原样保留。
     * 公式：c' = round( c × (1 − ratio) )。仅作 §1.3 token 复算对账用，不在运行期取色链路调用。
     */
    fun darken(token: Long, ratio: Float): Long {
        val factor = 1f - ratio
        return transformChannel(token) { channel ->
            (channel * factor).roundToInt().coerceIn(0, 255)
        }
    }

    /**
     * 提明度纯算术：每通道向 255 收拢 ratio 比例；alpha 高位字节原样保留。
     * 公式：c' = round( c + (255 − c) × ratio )。仅作 §1.3 token 复算对账用，不在运行期取色链路调用。
     */
    fun lighten(token: Long, ratio: Float): Long {
        return transformChannel(token) { channel ->
            (channel + (255 - channel) * ratio).roundToInt().coerceIn(0, 255)
        }
    }

    private inline fun transformChannel(token: Long, crossinline f: (Int) -> Int): Long {
        val alpha = (token shr 24) and 0xFFL
        val r = f(((token shr 16) and 0xFFL).toInt())
        val g = f(((token shr 8) and 0xFFL).toInt())
        val b = f((token and 0xFFL).toInt())
        return (alpha shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    /**
     * 按工具 / 色名取六色对应 ARGB（Int）。
     *
     * 匹配口径：先按 [InkPalette.label] 中文名匹配，再按枚举名忽略大小写匹配；
     * 未知工具名回退默认墨灰（[inkGray]），不抛异常。
     */
    fun derivedInkColor(tool: String): Int {
        val preset = InkPalette.entries.firstOrNull {
            it.label == tool || it.name.equals(tool.trim(), ignoreCase = true)
        }
        // 未知工具名回退默认墨灰（[inkGray]），不抛异常
        val color = resolvedColor(preset ?: return (inkGray and 0xFFFFFFFFL).toInt())
        return (color and 0xFFFFFFFFL).toInt()
    }
}
