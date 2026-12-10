package io.legado.app.core.a2.bagua2

/**
 * 卦象关系型别。
 *
 * 口径：错卦＝六爻全变（阴阳全反）；综卦＝上下颠倒（爻序逆序）；两者同时成立
 * 记 BOTH；皆不成立记 NONE。
 */
enum class Relation {
    NONE,
    CONTRARY,
    INVERTED,
    BOTH,
}

/**
 * 一卦结果。
 *
 * 爻序口径：初爻到上爻自下而上；下卦三爻居低三位，上卦三爻居高三位。
 *
 * @param index 本卦序号 0..63
 * @param lower 下卦卦序 0..7
 * @param upper 上卦卦序 0..7
 * @param clamped 合成序号越界被钳回 0..63
 * @param invalid 下卦或上卦本身为非法编码
 */
data class HexagramResult(
    val index: Int,
    val lower: Int,
    val upper: Int,
    val clamped: Boolean,
    val invalid: Boolean,
)

/**
 * 六十四卦装配器：上下卦合成本卦，并判定错卦 / 综卦关系。
 *
 * 为什么关系按位比对而不查表：错卦是逐爻取反、综卦是逐爻换位，用六位二进制
 * 直接推导出对照卦，不依赖固定卦序表；表一旦补漏，位运算口径仍然成立。
 */
object HexagramBuilder {

    /** 一卦六爻；外露常量避免各层各写魔数。 */
    const val YAO_COUNT: Int = 6

    /** 每卦三爻；上卦居高三位，移位基数 2^3。 */
    const val TRIGRAM_BITS: Int = 3

    /** 卦序硬顶；合法区间 0..63。 */
    const val INDEX_TOP: Int = 63

    /**
     * 上下卦合成本卦。
     *
     * 下卦居低三位、上卦居高三位；合成序号越界（防御性）钳到 [0,63] 并标 clamped。
     */
    fun build(lower: TrigramResult, upper: TrigramResult): HexagramResult {
        val raw = lower.index + (upper.index shl TRIGRAM_BITS)
        val clamped = raw < 0 || raw > INDEX_TOP
        val index = raw.coerceIn(0, INDEX_TOP)
        return HexagramResult(
            index = index,
            lower = lower.index,
            upper = upper.index,
            clamped = clamped,
            invalid = lower.invalid || upper.invalid,
        )
    }

    /** 错卦序号：六爻全变，即六位二进制逐位取反。 */
    fun contraryIndex(index: Int): Int = INDEX_TOP - index

    /** 综卦序号：六爻上下颠倒，即爻序逆序重排。 */
    fun invertedIndex(index: Int): Int {
        var out = 0
        for (i in 0 until YAO_COUNT) {
            val bit = (index shr i) and 1
            out = out or (bit shl (YAO_COUNT - 1 - i))
        }
        return out
    }

    /**
     * 判定两卦关系 [a] 与 [b]：错卦、综卦、两者皆是或无关。
     *
     * related 口径由上层据返回值是否 NONE 判定；本函数只给型别，不重复计数。
     */
    fun relationOf(a: HexagramResult, b: HexagramResult): Relation {
        val contrary = b.index == contraryIndex(a.index)
        val inverted = b.index == invertedIndex(a.index)
        return when {
            contrary && inverted -> Relation.BOTH
            contrary -> Relation.CONTRARY
            inverted -> Relation.INVERTED
            else -> Relation.NONE
        }
    }
}
