package io.legado.app.core.a2.bagua2

/**
 * 八卦编码结果。
 *
 * 爻序口径：自下而上为第 1、2、3 爻；初爻（下）作最低位，序号 = 初爻·1 +
 * 二爻·2 + 三爻·4，落 0..7。
 *
 * @param index 三爻合成的卦序 0..7
 * @param invalid 爻数不为 3，或出现非阴阳值；非法输入仍按兜底阳爻出卦
 * @param corrected 存在非阴阳值被兜底改成阳爻的爻位个数
 */
data class TrigramResult(
    val index: Int,
    val invalid: Boolean,
    val corrected: Int,
)

/**
 * 八卦编码器：三爻（阳 / 阴）合成一卦序号。
 *
 * 为什么初爻作低位：传统画卦自下而上，成卦时也按初、二、三爻叠位；把初爻放
 * 最低位，二进制序号与爻序同向，错卦/综卦换位时按位翻转即可，不必倒着重排。
 */
object TrigramEncoder {

    /** 卦序对应的卦名，按 index 0..7 固定排布。 */
    val NAMES: List<String> = listOf("坤", "艮", "坎", "巽", "震", "离", "兑", "乾")

    /** 阳爻标记。 */
    const val YANG: Int = 1

    /** 阴爻标记。 */
    const val YIN: Int = 0

    /** 一卦的爻数；外露常量避免各层各写魔数。 */
    const val YAO_COUNT: Int = 3

    /**
     * 由 [yaos] 合成卦序；列表第 0 位为初爻（下）。
     *
     * 口径：
     * 1. 爻数不为 3 → invalid，缺爻位按阳爻补；
     * 2. 爻值非 0 非 1 → invalid，该位取阳爻并计入 corrected；
     * 3. 合法三爻按二进制合成 0..7。
     */
    fun encode(yaos: List<Int>): TrigramResult {
        var invalid = yaos.size != YAO_COUNT
        var corrected = 0
        var index = 0

        for (position in 0 until YAO_COUNT) {
            val raw = yaos.getOrElse(position) { YANG }
            val bit = when (raw) {
                YANG -> YANG
                YIN -> YIN
                else -> {
                    invalid = true
                    corrected++
                    YANG
                }
            }
            index += bit shl position
        }

        return TrigramResult(index = index, invalid = invalid, corrected = corrected)
    }

    /** 取卦名；序号越界回退坤卦名，避免上层再判键缺失。 */
    fun nameOf(index: Int): String = NAMES.getOrElse(index) { NAMES.first() }
}
