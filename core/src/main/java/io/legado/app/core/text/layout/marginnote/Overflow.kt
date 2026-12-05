package io.legado.app.core.text.layout.marginnote

import kotlin.math.ceil
import kotlin.math.floor

/**
 * 超额批注的去处策略。
 */
enum class OverflowMode {

    /** 截断：页边只留首行完整内容，行尾补省略标记；不切首行的字。 */
    TRUNCATE,

    /** 缩字号重排：压到可读下限再排一次，仍放不下才继续降级。 */
    REFLOW,

    /** 整条移到脚注区：页边不留，注文原样带走。 */
    FOOTNOTE,
}

/**
 * 批注最终落位裁决。
 */
enum class Placement {

    /** 原样放进页边，注文完整。 */
    FITS,

    /** 截断落位：首行完整保留，尾部以省略标记收尾。 */
    KEPT_HEAD,

    /** 整条移出页边，进脚注区。 */
    MOVED,

    /** 三种策略都接不住：返回空，不许留半截注文。 */
    DROPPED,
}

/**
 * 溢出裁决结果。
 *
 * @property output 落位注文；[Placement.DROPPED] 时为空串。
 * @property placement 最终落位，见 [Placement]。
 * @property resolvedMode 实际采用的策略；降级到脚注时记 [OverflowMode.FOOTNOTE]。
 * @property reflowed 是否经过缩字号重排才放下。
 */
data class OverflowResult(
    val output: String,
    val placement: Placement,
    val resolvedMode: OverflowMode,
    val reflowed: Boolean,
)

/**
 * 溢出裁决器：决定超额批注截断、重排还是移脚注；只做去处决策，不换行、不画字。
 *
 * 〔降级次序〕先按请求策略试；侧边接不住再整条移脚注；脚注容量也不够才丢弃。
 * 丢弃是最后一档：返回空串，绝不返回半截注文——半条注在读者眼里与错注不可区分。
 */
object Overflow {

    /** 截断行尾省略标记。 */
    const val ELLIPSIS = "…"

    /**
     * 裁决一条超额批注。
     *
     * @param note 批注（含侧边行数与脚注字数容量）。
     * @param box 页边几何。
     * @param mode 请求的溢出策略。
     */
    fun overflow(note: MarginNote, box: MarginBox, mode: OverflowMode): OverflowResult {
        val text = note.text
        if (text.isEmpty()) return dropped(mode)

        val shrink = Shrink.shrink(note, box)
        val cpl = shrink.charsPerLine

        // 侧边当前方案放得下：注文完整落位。FOOTNOTE 策略页边不留，直接进脚注裁决。
        if (mode != OverflowMode.FOOTNOTE && shrink.status == ShrinkStatus.OK && cpl >= 1) {
            val requiredLines = ceil(text.length / cpl.toFloat()).toInt()
            if (requiredLines <= note.availableLines) {
                return OverflowResult(text, Placement.FITS, mode, reflowed = false)
            }
        }

        return when (mode) {
            OverflowMode.TRUNCATE -> truncate(note, cpl) ?: moveToFootnote(note)
            OverflowMode.REFLOW -> reflow(note, box) ?: moveToFootnote(note)
            OverflowMode.FOOTNOTE -> moveToFootnote(note)
        }
    }

    /** 截断：首行整字保留，补省略标记；列宽容不下一字时返回 null 交降级链。 */
    private fun truncate(note: MarginNote, cpl: Int): OverflowResult? {
        if (cpl < 1) return null
        val head = note.text.take(cpl)
        return OverflowResult(head + ELLIPSIS, Placement.KEPT_HEAD, OverflowMode.TRUNCATE, reflowed = false)
    }

    /** 压到可读下限重排：仍放得下记 FITS（reflowed）；放不下返回 null 交降级链。 */
    private fun reflow(note: MarginNote, box: MarginBox): OverflowResult? {
        val floorSize = box.minReadablePx.coerceAtLeast(0f)
        if (floorSize <= 0f) return null
        val floorChars = floor(box.marginPx / floorSize).toInt()
        if (floorChars < 1) return null
        val floorLines = ceil(note.text.length / floorChars.toFloat()).toInt()
        if (floorLines > note.availableLines) return null
        return OverflowResult(note.text, Placement.FITS, OverflowMode.REFLOW, reflowed = true)
    }

    /** 整条移脚注：脚注字数容量够则 MOVED；不够返回空串 DROPPED。 */
    private fun moveToFootnote(note: MarginNote): OverflowResult =
        if (note.text.length <= note.footnoteChars) {
            OverflowResult(note.text, Placement.MOVED, OverflowMode.FOOTNOTE, reflowed = false)
        } else {
            dropped(OverflowMode.FOOTNOTE)
        }

    private fun dropped(mode: OverflowMode): OverflowResult =
        OverflowResult("", Placement.DROPPED, mode, reflowed = false)
}
