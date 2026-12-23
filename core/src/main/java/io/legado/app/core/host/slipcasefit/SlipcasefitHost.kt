package io.legado.app.core.host.slipcasefit

/**
 * 函套合套宿主。
 * 为什么单独算：长余、高余与换套判定必须共用同一套内腔口径，
 * 分开算会出现"余量充足却判换套"或"塞不进却判合用"。
 * 适用条件：纯整数内存几何，不做 IO，不取系统时钟。
 */
class SlipcasefitHost {

    fun resolve(input: SlipcasefitInput): SlipcasefitResult {
        if (input.bookLength < 0 || input.bookHeight < 0) {
            return SlipcasefitResult.Failed(CODE_ILLEGAL_BOOK, KEY_ILLEGAL_BOOK)
        }
        if (input.cavityLength < 0 || input.cavityHeight < 0) {
            return SlipcasefitResult.Failed(CODE_ILLEGAL_CAVITY, KEY_ILLEGAL_CAVITY)
        }
        if (input.cavityLength == 0 || input.cavityHeight == 0) {
            return SlipcasefitResult.Failed(CODE_BAD_CAVITY, KEY_BAD_CAVITY)
        }
        if (input.bookLength == 0 || input.bookHeight == 0) {
            return SlipcasefitResult.Empty(KEY_NO_BOOK)
        }
        val lengthGap = gap(input.cavityLength, input.bookLength)
        val heightGap = gap(input.cavityHeight, input.bookHeight)
        if (lengthGap < 0 || heightGap < 0) {
            return SlipcasefitResult.Degraded(
                lengthGap = lengthGap,
                heightGap = heightGap,
                reasonKey = KEY_OVERSIZE
            )
        }
        val swap = needSwap(lengthGap, heightGap)
        val min = minGap(lengthGap, heightGap)
        return SlipcasefitResult.Ready(
            lengthGap = lengthGap,
            heightGap = heightGap,
            needSwap = swap,
            minGap = min
        )
    }

    /** 单轴余量：内腔减书；入参非法给 0。 */
    fun gap(cavity: Int, book: Int): Int {
        if (cavity < 0 || book < 0) return 0
        return cavity - book
    }

    /** 是否换套：任一轴余量小于阈值（2）即换。 */
    fun needSwap(lengthGap: Int, heightGap: Int): Boolean {
        if (lengthGap < 0 || heightGap < 0) return true
        return lengthGap < SWAP_GAP || heightGap < SWAP_GAP
    }

    /** 两轴余量中的较小值，供壳层标注最紧一侧；负数原样保留。 */
    fun minGap(lengthGap: Int, heightGap: Int): Int {
        return if (lengthGap <= heightGap) lengthGap else heightGap
    }

    /** 余量是否宽裕：两轴都不小于宽裕阈值。 */
    fun isRoomy(lengthGap: Int, heightGap: Int): Boolean {
        if (lengthGap < 0 || heightGap < 0) return false
        return lengthGap >= ROOMY_GAP && heightGap >= ROOMY_GAP
    }

    /** 缺口长度：某轴塞不进时超出多少；未超给 0。 */
    fun overshoot(cavity: Int, book: Int): Int {
        if (cavity < 0 || book < 0) return 0
        return if (book > cavity) book - cavity else 0
    }

    companion object {
        const val CODE_ILLEGAL_BOOK = 1
        const val CODE_ILLEGAL_CAVITY = 2
        const val CODE_BAD_CAVITY = 3

        const val KEY_ILLEGAL_BOOK = "slipcase.fit.illegal_book"
        const val KEY_ILLEGAL_CAVITY = "slipcase.fit.illegal_cavity"
        const val KEY_BAD_CAVITY = "slipcase.fit.bad_cavity"
        const val KEY_NO_BOOK = "slipcase.fit.no_book"
        const val KEY_OVERSIZE = "slipcase.fit.oversize"

        private const val SWAP_GAP = 2
        private const val ROOMY_GAP = 5
    }
}
