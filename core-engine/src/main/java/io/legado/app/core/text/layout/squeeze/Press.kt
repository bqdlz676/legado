package io.legado.app.core.text.layout.squeeze

import kotlin.math.ceil

/**
 * 行内挤压裁决结果（不可变）。
 *
 * 〔档位口径〕
 *  - [Fits]：所需宽 ≤ 剩余宽，原样落位，不压。
 *  - [Pressed]：均摊后每字仍在可读下限之上，给出压后每字宽。
 *  - [TooMuch]：再压就低于可读下限，字会互相叠压；本层不许压到不可读，交让行 / 断点层。
 *  - [NoRoom]：本行剩余宽已非正，无挤压空间。
 *  - [Invalid]：单字宽或可读下限为非正，字宽模型本身非法，无法参与折算。
 */
sealed class PressVerdict {

    /** 放得下，不压。 */
    object Fits : PressVerdict()

    /**
     * 挤压可行。
     *
     * @param originalPerCharPx 挤压前每字宽（px）。
     * @param pressedPerCharPx 压后每字宽（px），≥ 可读下限。
     * @param charCount 本行参与挤压的字数，按所需宽 / 单字宽向上取整。
     */
    data class Pressed(
        val originalPerCharPx: Double,
        val pressedPerCharPx: Double,
        val charCount: Int,
    ) : PressVerdict()

    /** 压后每字低于可读下限，判不可压。 */
    object TooMuch : PressVerdict()

    /** 本行已无剩余宽。 */
    object NoRoom : PressVerdict()

    /** 字宽或下限为非正，模型非法。 */
    object Invalid : PressVerdict()
}

/**
 * 竖排行内挤压：把超宽的一行在剩余宽内均摊压紧，每字不得窄于可读下限。
 *
 * 〔为什么均摊到每字〕整行超宽时挤压量须平摊到全部参与字上，集中压在个别字上
 * 会把那几个字压成墨团；下限把守的是可读性，跌破即放弃挤压，不靠继续缩字硬塞。
 * 纯函数：不改入参，同一输入两次结果逐字段一致。
 */
object Press {

    /**
     * 裁决一行是否需要挤压、能否压到剩余宽内。
     *
     * @param needPx 本行所需总宽（px）。
     * @param availPx 本行剩余可用宽（px）。
     * @param perCharPx 挤压前每字宽（px）；≤0 判 [PressVerdict.Invalid]。
     * @param minCharPx 可读下限每字宽（px）；≤0 判 [PressVerdict.Invalid]。
     */
    fun press(
        needPx: Double,
        availPx: Double,
        perCharPx: Double,
        minCharPx: Double,
    ): PressVerdict {
        if (perCharPx <= 0.0 || minCharPx <= 0.0) return PressVerdict.Invalid
        if (availPx <= 0.0) return PressVerdict.NoRoom
        if (needPx <= 0.0 || needPx <= availPx) return PressVerdict.Fits

        val charCount = ceil(needPx / perCharPx).toInt()
        if (charCount <= 0) return PressVerdict.Fits

        // 压后每字宽 = 剩余宽 / 字数；等价于按 needPx 等比回缩。
        val pressedPerCharPx = availPx / charCount
        if (pressedPerCharPx < minCharPx) return PressVerdict.TooMuch
        return PressVerdict.Pressed(
            originalPerCharPx = perCharPx,
            pressedPerCharPx = pressedPerCharPx,
            charCount = charCount,
        )
    }
}
