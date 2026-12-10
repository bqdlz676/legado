package io.legado.app.core.a2.searchidx2

/** 解码结论：合法还原与越界损坏互斥；损坏显式标 Corrupt 返空，不抛异常到内核边界。 */
sealed interface DecodeOutcome {

    /** 合法解码出的位置列表；已还原为绝对位置，非递减。 */
    data class Decoded(val positions: List<Int>) : DecodeOutcome

    /**
     * 编码损坏：差分回退、位置为负等越界情形。
     *
     * @param reason 损坏结论字符串；保留备查，便于上层定位是哪一段编码出错
     */
    data class Corrupt(val reason: String) : DecodeOutcome
}

/**
 * 位置列表差分编解码器。
 *
 * 编码口径：首项保留绝对位置，其后每项存与前一项的差（delta）。位置序列本身递增，
 * 差分普遍是小整数，压缩后位数更省；解码只需一次线性累加，不做二分或递归，
 * 天然不会出现回溯死循环。
 *
 * 为什么不在编码端校验输入是否有序：编码端只负责换进制，输入是否合法由索引构建层
 * 保证；解码端才对不可信编码做越界判定，两端职责分开，编码器可复用在任意整数序列上。
 */
object PostingCoder {

    /**
     * 差分编码。输入为空时返回空列表，不造占位差分。
     */
    fun encode(positions: List<Int>): List<Int> {
        if (positions.isEmpty()) return emptyList()
        val code = mutableListOf<Int>()
        var previous = 0
        positions.forEachIndexed { index, pos ->
            if (index == 0) {
                code.add(pos)
            } else {
                code.add(pos - previous)
            }
            previous = pos
        }
        return code
    }

    /**
     * 差分解码并做越界校验。
     *
     * 损坏判定：首项为负；任一步差分使位置回退（新位置小于前一位置）；累计位置为负。
     * 命中任一情形即判 Corrupt 返空，不再继续还原剩余项，避免把坏数据当成合法位置。
     */
    fun decode(code: List<Int>): DecodeOutcome {
        if (code.isEmpty()) return DecodeOutcome.Decoded(emptyList())

        val positions = mutableListOf<Int>()
        var previous = 0
        code.forEachIndexed { index, delta ->
            val pos = previous + delta
            when {
                index == 0 && pos < 0 -> return DecodeOutcome.Corrupt("首项位置为负：$pos")
                index > 0 && pos < previous ->
                    return DecodeOutcome.Corrupt("差分回退：位置 $pos 小于前一位置 $previous")
                pos < 0 -> return DecodeOutcome.Corrupt("累计位置为负：$pos")
                else -> {
                    positions.add(pos)
                    previous = pos
                }
            }
        }
        return DecodeOutcome.Decoded(positions = positions)
    }
}
