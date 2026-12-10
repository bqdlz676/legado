package io.legado.app.core.a2.theme2

import kotlin.math.roundToInt

/** 四槽位：背景 / 正文 / 强调 / 弱化；槽位语义固定，上层按槽取色而不是认具体色值。 */
enum class PaletteSlot { BACKGROUND, BODY, ACCENT, MUTED }

/**
 * 单槽落盘结果。
 *
 * @param argb 最终色值（0xAARRGGBB 打包 Int）
 * @param assumed true＝该槽缺输入，由同色系兄弟色减淡/加深派生
 * @param invalid true＝输入色值非法，已回落本槽默认色；非法优先于派生，不进减淡链路
 */
data class SlotColor(val argb: Int, val assumed: Boolean, val invalid: Boolean)

/**
 * 色板装配：四槽背景/正文/强调/弱化，每槽落一个 ARGB 整型。
 *
 * 缺槽不抛空：按同色系兄弟色减淡或加深派生，标 assumed；输入色值非法（透明 alpha）
 * 判 invalid 回落本槽默认色。为什么派生只取同色系兄弟而不是跨槽硬凑：跨槽混色会把
 * 背景的灰偏进正文，对比度由 [Contrast] 另行复核，本层只保证色板自洽可落盘。
 */
class Palette(input: Map<PaletteSlot, Int> = emptyMap()) {

    private val resolved: Map<PaletteSlot, SlotColor>

    /** 缺槽派生条数；非法色值条数。 */
    val assumedCount: Int
    val invalidCount: Int

    init {
        val validInputs = HashMap<PaletteSlot, Int>()
        val builder = HashMap<PaletteSlot, SlotColor>()
        var invalid = 0

        // 第一遍：先把合法输入收进候选池；非法槽直接回落默认，不参与后续派生。
        for (slot in PaletteSlot.entries) {
            val raw = input[slot]
            if (raw == null) continue
            if (isValidColor(raw)) {
                validInputs[slot] = raw
            } else {
                builder[slot] = SlotColor(defaultColor(slot), assumed = false, invalid = true)
                invalid++
            }
        }

        // 第二遍：合法输入原样落盘；缺槽在候选池里找同色系兄弟派生，候选池空时回落默认，仍标 assumed。
        var assumed = 0
        for (slot in PaletteSlot.entries) {
            if (builder.containsKey(slot)) continue
            val raw = validInputs[slot]
            if (raw != null) {
                builder[slot] = SlotColor(raw, assumed = false, invalid = false)
                continue
            }
            val donor = donorFor(slot, validInputs.keys)
            val derived = if (donor == null) {
                defaultColor(slot)
            } else {
                derive(slot, validInputs.getValue(donor))
            }
            builder[slot] = SlotColor(derived, assumed = true, invalid = false)
            assumed++
        }

        resolved = builder
        assumedCount = assumed
        invalidCount = invalid
    }

    /** 取某槽落盘结果；四槽在构造时全部填满，不存在缺键。 */
    fun slot(s: PaletteSlot): SlotColor = resolved.getValue(s)

    /** 取某槽 ARGB 整型；等价于 slot(s).argb，供上层直接上色。 */
    fun argb(s: PaletteSlot): Int = slot(s).argb

    /** 全部被派生（assumed）的槽位，供上层判断这套色板有多少是猜出来的。 */
    fun assumedSlots(): List<PaletteSlot> =
        PaletteSlot.entries.filter { resolved.getValue(it).assumed }

    /** 全部被判 invalid 回落默认的槽位。 */
    fun invalidSlots(): List<PaletteSlot> =
        PaletteSlot.entries.filter { resolved.getValue(it).invalid }

    /** 合法闸：alpha 为 0 的透明色在背景/正文槽上不可用，判非法交回落支路。 */
    private fun isValidColor(argb: Int): Boolean = (argb ushr 24) != 0

    /** 派生施主优先级：正文与背景互为深浅施主，强调/弱化先靠正文。 */
    private fun donorFor(slot: PaletteSlot, pool: Set<PaletteSlot>): PaletteSlot? {
        val order = when (slot) {
            PaletteSlot.BACKGROUND -> listOf(PaletteSlot.BODY, PaletteSlot.MUTED, PaletteSlot.ACCENT)
            PaletteSlot.BODY -> listOf(PaletteSlot.BACKGROUND, PaletteSlot.MUTED, PaletteSlot.ACCENT)
            PaletteSlot.ACCENT -> listOf(PaletteSlot.BODY, PaletteSlot.BACKGROUND, PaletteSlot.MUTED)
            PaletteSlot.MUTED -> listOf(PaletteSlot.BODY, PaletteSlot.BACKGROUND, PaletteSlot.ACCENT)
        }
        return order.firstOrNull { it in pool }
    }

    /** 按槽位语义做同色系派生：背景/弱化往亮里走，正文往暗里走，强调轻度提亮。 */
    private fun derive(slot: PaletteSlot, donor: Int): Int = when (slot) {
        PaletteSlot.BACKGROUND -> lighten(donor, 0.72)
        PaletteSlot.BODY -> darken(donor, 0.30)
        PaletteSlot.ACCENT -> lighten(donor, 0.34)
        PaletteSlot.MUTED -> lighten(donor, 0.46)
    }

    private fun defaultColor(slot: PaletteSlot): Int = when (slot) {
        PaletteSlot.BACKGROUND -> 0xFFF5EFE3.toInt()
        PaletteSlot.BODY -> 0xFF2A251E.toInt()
        PaletteSlot.ACCENT -> 0xFF9A6A33.toInt()
        PaletteSlot.MUTED -> 0xFF8D8477.toInt()
    }

    private fun channels(argb: Int): IntArray {
        val a = (argb ushr 24) and 0xFF
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return intArrayOf(a, r, g, b)
    }

    private fun pack(a: Int, r: Int, g: Int, b: Int): Int =
        ((a and 0xFF) shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    /** 线性插值混色：t=0 取 c1，t=1 取 c2；alpha 随分量一起插值，避免派生色变透明。 */
    private fun mix(c1: Int, c2: Int, t: Double): Int {
        val x = channels(c1)
        val y = channels(c2)
        val out = IntArray(4)
        for (i in 0..3) {
            out[i] = (x[i] + (y[i] - x[i]) * t).roundToInt().coerceIn(0, 255)
        }
        return pack(out[0], out[1], out[2], out[3])
    }

    /** 往白里减淡：frac 越大越接近纯白。 */
    private fun lighten(argb: Int, frac: Double): Int = mix(argb, WHITE, frac)

    /** 往黑里加深：frac 越大越接近纯黑。 */
    private fun darken(argb: Int, frac: Double): Int = mix(argb, BLACK, frac)

    private companion object {
        val WHITE = 0xFFFFFFFF.toInt()
        val BLACK = 0xFF000000.toInt()
    }
}
