package io.legado.app.core.text.layout.squeeze

import kotlin.math.floor
import kotlin.math.min

/**
 * 挤压不可行时的断点裁决结果（不可变）。
 *
 * 〔断点优先级〕[PunctBreak] 标点后 > [SpaceBreak] 词界空格 > [HardBreak] 硬切；
 * 两段拼接逐字等于原文，断点字符归首段，不丢字、不添字。
 *  - [PunctBreak]：断在 marks 收录的标点之后，引文语气不断在半句中间。
 *  - [SpaceBreak]：无合适标点，断在最后一个词界空格之后。
 *  - [HardBreak]：既无标点也无空格，按容量硬切；留待上层连字符 / 断行层复核。
 *  - [Empty]：剩余宽连一个字都放不下，本段整段下沉，不在此处切。
 */
sealed class BreakVerdict {

    /** 首段（留在本行）。 */
    abstract val head: String

    /** 尾段（挪下一行）。 */
    abstract val tail: String

    /** 断点位置：等于首段长度，拼接 `head + tail` 逐字还原原文。 */
    abstract val at: Int

    /** 断在标点之后。 */
    data class PunctBreak(
        override val head: String,
        override val tail: String,
        override val at: Int,
    ) : BreakVerdict()

    /** 断在最后一个空格之后。 */
    data class SpaceBreak(
        override val head: String,
        override val tail: String,
        override val at: Int,
    ) : BreakVerdict()

    /** 无词界可依，按容量硬切。 */
    data class HardBreak(
        override val head: String,
        override val tail: String,
        override val at: Int,
    ) : BreakVerdict()

    /** 一行放不下一个字：整段下沉，不出断点。 */
    object Empty : BreakVerdict() {
        override val head: String = ""
        override val tail: String = ""
        override val at: Int = 0
    }
}

/**
 * 行末断点选择：在剩余宽内挑最体面的断点，而不是逢字就切。
 *
 * 〔为什么优先标点〕古籍引文 / 注文断在句读之后，下一行起读仍是完整句群；
 * 退一步断在词界空格，最后才按字数硬切。标点表由上层按语种注入，本层不猜
 * 标点身份。纯函数：不改入参，空文本与非法宽返回 [BreakVerdict.Empty] 不崩。
 */
object Break {

    /**
     * 在剩余宽内为本段选断点。
     *
     * @param text 待排文本；空串判 [BreakVerdict.Empty]。
     * @param roomPx 本行剩余宽（px）。
     * @param perCharPx 单字宽（px）；≤0 无法折算容量，判 [BreakVerdict.Empty]。
     * @param marks 可作为断点的标点字符集；断在该字符之后。
     */
    fun breakAt(
        text: String,
        roomPx: Double,
        perCharPx: Double,
        marks: Set<Char>,
    ): BreakVerdict {
        if (text.isEmpty() || perCharPx <= 0.0 || roomPx <= 0.0) return BreakVerdict.Empty

        val capacity = floor(roomPx / perCharPx).toInt()
        if (capacity <= 0) return BreakVerdict.Empty
        val n = min(capacity, text.length)

        val markPos = lastIndexIn(text, n) { it in marks }
        if (markPos >= 0) return split(text, markPos + 1) { h, t, at ->
            BreakVerdict.PunctBreak(h, t, at)
        }

        val spacePos = lastIndexIn(text, n) { it == ' ' }
        if (spacePos >= 0) return split(text, spacePos + 1) { h, t, at ->
            BreakVerdict.SpaceBreak(h, t, at)
        }

        return split(text, n) { h, t, at -> BreakVerdict.HardBreak(h, t, at) }
    }

    private inline fun lastIndexIn(text: String, n: Int, pred: (Char) -> Boolean): Int {
        var pos = -1
        for (i in 0 until n) if (pred(text[i])) pos = i
        return pos
    }

    private inline fun split(
        text: String,
        at: Int,
        build: (String, String, Int) -> BreakVerdict,
    ): BreakVerdict = build(text.substring(0, at), text.substring(at), at)
}
