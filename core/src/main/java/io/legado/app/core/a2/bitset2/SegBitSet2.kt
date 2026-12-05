package io.legado.app.core.a2.bitset2

/**
 * 分段位图内核：64 位一词分段落位；交 / 并 / 差、前缀 rank、第 k 个置位 select、
 * 稀疏 / 稠密形态按阈值推定。
 *
 * 纯计算：无 IO、无线程、无可变全局；实例内可变词表只服务本对象，不跨实例共享。
 * 本层只做位运算与形态推定；持久化、序列化与排序展示归上层。
 */
class SegBitSet2 private constructor(
    private val words: MutableList<Long>,
) {

    /** 由初始下标列表构造；重复下标天然去重。 */
    constructor(vararg indices: Int) : this(ArrayList<Long>()) {
        indices.forEach { set(it) }
    }

    private fun ensure(word: Int) {
        while (words.size <= word) words.add(0L)
    }

    /** 置位；下标 <0 标 INVALID 不落位；其余 PLAIN。 */
    fun set(index: Int): BitMark2 {
        if (index < 0) return BitMark2.INVALID
        val w = BitSeg2.wordOf(index)
        ensure(w)
        words[w] = words[w] or BitSeg2.bitMask(index)
        return BitMark2.PLAIN
    }

    /** 清位；下标 <0 标 INVALID；清不存在的位仍 PLAIN，不扩词表。 */
    fun clear(index: Int): BitMark2 {
        if (index < 0) return BitMark2.INVALID
        val w = BitSeg2.wordOf(index)
        if (w >= words.size) return BitMark2.PLAIN
        words[w] = words[w] and BitSeg2.bitMask(index).inv()
        return BitMark2.PLAIN
    }

    /** 取值；负下标或越出词表回 false，不抛异常。 */
    fun get(index: Int): Boolean {
        if (index < 0) return false
        val w = BitSeg2.wordOf(index)
        if (w >= words.size) return false
        return (words[w] and BitSeg2.bitMask(index)) != 0L
    }

    /** 置位总数。 */
    fun cardinality(): Int = words.sumOf { it.countOneBits() }

    /** 当前位容量（词表长度 ×64），尾部零词不计入有效跨度。 */
    private fun capacity(): Int = BitSeg2.spanOf(words.size)

    /** 交集：按短词表逐词 AND，短表之外无位可交。 */
    fun and(other: SegBitSet2): SegBitSet2 {
        val n = minOf(words.size, other.words.size)
        val out = ArrayList<Long>(n)
        for (w in 0 until n) out.add(words[w] and other.words[w])
        return SegBitSet2(out)
    }

    /** 并集：按长词表逐词 OR，缺词按 0 参与。 */
    fun or(other: SegBitSet2): SegBitSet2 {
        val n = maxOf(words.size, other.words.size)
        val out = ArrayList<Long>(n)
        for (w in 0 until n) {
            val a = if (w < words.size) words[w] else 0L
            val b = if (w < other.words.size) other.words[w] else 0L
            out.add(a or b)
        }
        return SegBitSet2(out)
    }

    /** 差集：本集减去另一集置位；另一集缺位按 0。 */
    fun diff(other: SegBitSet2): SegBitSet2 {
        val out = ArrayList<Long>(words.size)
        for (w in words.indices) {
            val b = if (w < other.words.size) other.words[w] else 0L
            out.add(words[w] and b.inv())
        }
        return SegBitSet2(out)
    }

    /**
     * 前缀 rank：统计 [0, index] 内置位数。
     * index <0 标 INVALID；越出词表容量夹回末位标 CLAMPED；空表 rank 为 0。
     */
    fun rank(index: Int): Rank2 {
        if (index < 0) return Rank2(index, 0, BitMark2.INVALID)
        val cap = capacity()
        val clamped = cap == 0 || index >= cap
        val last = if (clamped) maxOf(cap - 1, 0) else index
        var count = 0
        val full = BitSeg2.wordOf(last)
        for (w in 0 until full) count += words[w].countOneBits()
        if (full < words.size) {
            val partial = words[full] and BitSeg2.maskUpTo(last and 63)
            count += partial.countOneBits()
        }
        return Rank2(index, count, if (clamped) BitMark2.CLAMPED else BitMark2.PLAIN)
    }

    /**
     * 第 k 个置位（0 起）。
     * k <0 标 INVALID；k ≥ 基数回 -1 标 INVALID；命中 PLAIN。
     */
    fun select(k: Int): Select2 {
        if (k < 0) return Select2(k, -1, BitMark2.INVALID)
        var seen = 0
        for (w in words.indices) {
            val c = words[w].countOneBits()
            if (seen + c > k) {
                var within = k - seen
                var word = words[w]
                var b = 0
                while (b < BitSeg2.BITS_PER_WORD) {
                    if ((word and 1L) != 0L) {
                        if (within == 0) return Select2(k, w * BitSeg2.BITS_PER_WORD + b, BitMark2.PLAIN)
                        within--
                    }
                    word = word ushr 1
                    b++
                }
            }
            seen += c
        }
        return Select2(k, -1, BitMark2.INVALID)
    }

    /** 全部置位下标，升序；空集回空表。 */
    fun indices(): List<Int> {
        val out = ArrayList<Int>()
        for (w in words.indices) {
            var word = words[w]
            var b = 0
            while (word != 0L) {
                if ((word and 1L) != 0L) out.add(w * BitSeg2.BITS_PER_WORD + b)
                word = word ushr 1
                b++
            }
        }
        return out
    }

    /**
     * 密度与形态推定：密度 = 基数 /（最大置位下标 +1）。
     * 空集无跨度，标 ASSUMED 落稀疏；阈值越界 [0,1] 夹回端点标 CLAMPED；
     * 密度 ≥ 阈值落 DENSE，否则 SPARSE。
     */
    fun density(threshold: Double): Density2 {
        val cards = cardinality()
        if (cards == 0) {
            return Density2(0, 0, 0.0, BitForm2.SPARSE, BitMark2.ASSUMED)
        }
        val clampedThreshold = threshold < 0.0 || threshold > 1.0
        val t = threshold.coerceIn(0.0, 1.0)
        val max = indices().max()
        val span = max + 1
        val d = cards.toDouble() / span
        val form = if (d >= t) BitForm2.DENSE else BitForm2.SPARSE
        val mark = if (clampedThreshold) BitMark2.CLAMPED else BitMark2.PLAIN
        return Density2(cards, span, d, form, mark)
    }
}
