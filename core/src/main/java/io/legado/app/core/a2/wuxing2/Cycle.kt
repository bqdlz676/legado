package io.legado.app.core.a2.wuxing2

/**
 * 五行轮转结果。
 *
 * @param element 落位五行；起始未知时为 [Element.UNKNOWN]
 * @param wrapped 步数绝对值满一轮（≥5）经取模回绕
 * @param invalid 起始五行未知，轮转方向非法，不落位
 */
data class CycleStep(
    val element: Element,
    val wrapped: Boolean,
    val invalid: Boolean,
)

/**
 * 五行轮转：正数步沿相生序推进，负数步沿相克序逆推。
 *
 * 为什么正负分走两张序表：相生、相克本就是两套环，负步不是「反过来相生」，而是
 * 沿相克邻接反向往回退一条边；混在一条序表里取反偏移，会把两条边的方向语义搅在一起。
 * 步数满一轮按五取模，wrapped 只标记回绕发生，不丢步序信息。
 */
object Cycle {

    /** 相生序：木火土金水。 */
    private val GENERATING = listOf(Element.MU, Element.HUO, Element.TU, Element.JIN, Element.SHUI)

    /** 相克序：木土水火金（每项克下一项）。 */
    private val OVERCOMING = listOf(Element.MU, Element.TU, Element.SHUI, Element.HUO, Element.JIN)

    /**
     * 从 [start] 起轮转 [steps] 步。
     *
     * @param start 起始五行；UNKNOWN 判 invalid
     * @param steps 正数沿相生序推进；负数按绝对值沿相克序逆推；满轮取模标 wrapped
     */
    fun advance(start: Element, steps: Int): CycleStep {
        if (start == Element.UNKNOWN) {
            return CycleStep(Element.UNKNOWN, wrapped = false, invalid = true)
        }
        val wrapped = steps >= CYCLE || steps <= -CYCLE
        val normalized = ((steps % CYCLE) + CYCLE) % CYCLE
        val backSteps = (-steps) % CYCLE
        val index = when {
            steps >= 0 -> (GENERATING.indexOf(start) + normalized) % CYCLE
            else -> (OVERCOMING.indexOf(start) - backSteps + CYCLE) % CYCLE
        }
        val order = if (steps >= 0) GENERATING else OVERCOMING
        return CycleStep(element = order[index], wrapped = wrapped, invalid = false)
    }

    /** 一轮五行数；步数取模模数。 */
    private const val CYCLE = 5
}
