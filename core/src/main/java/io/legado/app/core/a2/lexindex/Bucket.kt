package io.legado.app.core.a2.lexindex

/**
 * 首字哈希分桶器。
 *
 * 为什么桶数取 2 的幂而不取质数：取模可换成位与（index = hash and (count - 1)），
 * 避开整数除法；扩桶时每旧桶沿掩码高位分裂为相邻两桶，整桶迁移不用重算全量散列。
 * 质数桶扩容必须重排所有条目，而阅读过程中词条集合会持续增容，这个收益随规模放大。
 */
object LexBucket {

    /** 默认桶数 2^4；取 2 的幂是本件全部位运算口径的前提，非幂次不保证掩码成立。 */
    const val BUCKET_COUNT: Int = 16

    /** 桶号下界（含）。 */
    private const val MIN_INDEX: Int = 0

    /** 桶号上界（含）；count 为 2 的幂时 count - 1 正好是低位全 1 的掩码。 */
    private val MAX_INDEX: Int = BUCKET_COUNT - 1

    /**
     * 词头散列：首字码位为基，混入次字码位扰相，降低同部首字扎堆落同桶。
     * 散列只要求同输入恒定，不要求密码学强度。
     */
    fun headwordHash(headword: String): Int {
        val first = headword.firstOrNull()?.code ?: 0
        val second = headword.getOrNull(1)?.code ?: 0
        return first * 31 + second
    }

    /**
     * 词头落桶：空白词头判 invalid 跳过，返回 null；有效词头散列后按掩码取桶号，
     * 越界防御性钳制到 [0, BUCKET_COUNT)。
     */
    fun bucketOf(headword: String): Int? {
        if (headword.isBlank()) return null
        return clampIndex(headwordHash(headword) and MAX_INDEX)
    }

    /**
     * 桶号钳制：越界判 clamped——负数落第 0 桶，超上限落末桶。
     * 为什么钳制而不是抛错：索引装载期脏条目不该中断整批建表，落尾桶后由统计层暴露长尾。
     */
    fun clampIndex(index: Int): Int = when {
        index < MIN_INDEX -> MIN_INDEX
        index > MAX_INDEX -> MAX_INDEX
        else -> index
    }

    /**
     * 扩桶迁移（翻倍口径）：旧桶 k 在 2N 新表中分裂为 k 与 k+N 两邻桶，归属由散列次高位决定。
     * 为什么按高位续接：2 的幂扩容等价于掩码左移一位，旧桶号直接落在新桶号低位，新位只补一个高位 bit。
     *
     * @param oldBucket 旧表桶号
     * @param hash 条目散列（与建表时同一散列口径）
     * @param oldCount 旧表桶数（必须为 2 的幂）
     */
    fun doubledBucket(oldBucket: Int, hash: Int, oldCount: Int = BUCKET_COUNT): Int {
        val highBit = (hash / oldCount) and 1
        return oldBucket + highBit * oldCount
    }
}
