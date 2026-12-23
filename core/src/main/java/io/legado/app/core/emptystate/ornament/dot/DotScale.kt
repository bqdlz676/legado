package io.legado.app.core.emptystate.ornament.dot

/**
 * 墨点半径分档：深度档 1..3 对应远 / 中 / 近三圈，近景大点少、远景小点多；
 * 总数有上限，超出按上限截断，不堆出满屏墨点。
 */
object DotScale {

    /** 单屏墨点总数上限。 */
    const val MAX_DOTS: Int = 36

    /** 各档半径（抽象像素）：档 1 远·小，档 2 中，档 3 近·大；下标 0 留空不用。 */
    private val RADIUS_BY_TIER: IntArray = intArrayOf(0, 2, 3, 5)

    /** 各档占比：近景大点一份、中景两份、远景小点三份，故大点最少小点最多。 */
    private const val BIG_SHARE: Int = 1
    private const val MID_SHARE: Int = 2
    private const val SMALL_SHARE: Int = 3
    private const val SHARE_SUM: Int = BIG_SHARE + MID_SHARE + SMALL_SHARE

    /** 档位钳到 1..3；非法档归最远（小点），不抛异常。 */
    fun tierOf(tier: Int): Int = tier.coerceIn(1, 3)

    /** 按档取半径：档 3 最大、档 1 最小。 */
    fun radiusOf(tier: Int): Int = RADIUS_BY_TIER[tierOf(tier)]

    /**
     * 给 [count] 个序号分派深度档：前段近景（大点少），后段远景（小点多）；
     * count ≤0 返回空表，count 超 [MAX_DOTS] 截到上限。
     */
    fun assignTiers(count: Int): List<Int> {
        val n = count.coerceAtMost(MAX_DOTS).coerceAtLeast(0)
        if (n == 0) return emptyList()
        var big = n * BIG_SHARE / SHARE_SUM
        var mid = n * MID_SHARE / SHARE_SUM
        var small = n - big - mid
        // 极小点数时占比会倒挂，防御性再平衡：保证 大点 ≤ 中点 ≤ 小点。
        if (big > mid) big = mid
        if (mid > small) {
            mid = small
            big = big.coerceAtMost(mid)
        }
        return buildList {
            repeat(big) { add(3) }
            repeat(mid) { add(2) }
            repeat(small) { add(1) }
        }
    }
}
