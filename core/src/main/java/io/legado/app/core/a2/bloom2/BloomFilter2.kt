package io.legado.app.core.a2.bloom2

/**
 * 布隆过滤内核：位图 + k 路双重哈希，支持添加、查询、误判率估算与不可变快照。
 *
 * 哈希口径：h1 取 FNV-1a 64 位，h2 取 MurmurHash3 x86_32 无符号；第 i 路位置 = (h1 + i·h2) mod m
 * （双重哈希，避免为每一路单独实现散列）。本包哈希原语私有自包含，不引用 hash2 包。
 *
 * 纯算约束：可变状态全部封装在实例内，不持线程、不做 IO、无可变全局；同序列入账的位图与快照可复现。
 * 空白条目不入位图并返 INVALID；空布隆估算误判率记 0，不除零。
 */
class BloomFilter2(private val spec: BloomSpec2) {

    private val bits: Int = spec.bits.coerceAtLeast(1)
    private val k: Int = spec.hashCount.coerceAtLeast(1)
    private val words = LongArray((bits + 63) / 64)

    private var addedCount = 0
    private var setBits = 0

    /** 入账条目；空 / 纯空白不入位图，返 INVALID。重复添加幂等置位，调用次数照计。 */
    fun add(item: String): Mark2 {
        if (item.isBlank()) return Mark2.INVALID
        for (pos in positions(item)) {
            val index = pos ushr 6
            val mask = 1L shl (pos and 63)
            if ((words[index] and mask) == 0L) {
                words[index] = words[index] or mask
                setBits++
            }
        }
        addedCount++
        return Mark2.PLAIN
    }

    /** 可能在查询：位图 k 位全 1 返 true（存在假阳性），有一位 0 返 false。空白返 false。 */
    fun mightContain(item: String): Boolean = probe(item) == Probe2.PROBABLE

    /** 查询回执：PROBABLE / ABSENT；空白条目按 ABSENT 收口。 */
    fun probe(item: String): Probe2 {
        if (item.isBlank()) return Probe2.ABSENT
        for (pos in positions(item)) {
            if ((words[pos ushr 6] and (1L shl (pos and 63))) == 0L) return Probe2.ABSENT
        }
        return Probe2.PROBABLE
    }

    /**
     * 估算误判率：(已置位位数 / 位宽)^k。
     * 空布隆（入账 0 次）记 0.0；位宽恒 ≥1，不除零。
     */
    fun estimateFpp(): Double {
        if (addedCount == 0 || setBits == 0) return 0.0
        val load = setBits.toDouble() / bits
        return Math.pow(load, k.toDouble())
    }

    /** 取只读快照：冻结当前位宽、路数、入账次数、置位数与估算误判率。 */
    fun snapshot(): BloomSnapshot2 = BloomSnapshot2(
        bits = bits,
        hashCount = k,
        addedCount = addedCount,
        setBits = setBits,
        estimatedFpp = estimateFpp(),
    )

    // —— 私有哈希原语（包内自包含） ——

    /** 双重哈希位置序列：第 i 路 = (h1 + i·h2) mod m，数学模保证非负。 */
    private fun positions(item: String): IntArray {
        val h1 = fnv64(item)
        val h2 = murmur32u(item)
        val out = IntArray(k)
        var acc = h1
        for (i in 0 until k) {
            out[i] = mathMod(acc, bits)
            acc += h2
        }
        return out
    }

    private fun mathMod(x: Long, m: Int): Int {
        val r = x % m
        return if (r < 0) (r + m).toInt() else r.toInt()
    }

    /** FNV-1a 64 位（有符号 Long 位模式）。 */
    private fun fnv64(text: String): Long {
        var h = -3750763034362895579L
        for (ch in text) {
            h = h xor ch.code.toLong()
            h *= 1099511628211L
        }
        return h
    }

    /** MurmurHash3 x86_32，返回无符号 Long（0 .. 2^32-1）。 */
    private fun murmur32u(text: String): Long {
        val bytes = text.encodeToByteArray()
        var h = 0L
        val n = bytes.size
        val rounded = (n / 4) * 4
        val c1 = 0xcc9e2d51L
        val c2 = 0x1b873593L
        val mask = 0xFFFFFFFFL

        var i = 0
        while (i < rounded) {
            var k = (bytes[i].toLong() and mask) or
                ((bytes[i + 1].toLong() and mask) shl 8) or
                ((bytes[i + 2].toLong() and mask) shl 16) or
                ((bytes[i + 3].toLong() and mask) shl 24)
            k = (k * c1) and mask
            k = ((k shl 15) or (k ushr 17)) and mask
            k = (k * c2) and mask
            h = h xor k
            h = ((h shl 13) or (h ushr 19)) and mask
            h = (h * 5 + 0xe6546b64L) and mask
            i += 4
        }

        var k = 0L
        if (n - rounded >= 3) k = k xor ((bytes[rounded + 2].toLong() and mask) shl 16)
        if (n - rounded >= 2) k = k xor ((bytes[rounded + 1].toLong() and mask) shl 8)
        if (n - rounded >= 1) {
            k = k xor (bytes[rounded].toLong() and mask)
            k = (k * c1) and mask
            k = ((k shl 15) or (k ushr 17)) and mask
            k = (k * c2) and mask
            h = h xor k
        }

        h = h xor n.toLong()
        h = h xor (h ushr 16); h = (h * 0x85ebca6bL) and mask
        h = h xor (h ushr 13); h = (h * 0xc2b2ae35L) and mask
        h = h xor (h ushr 16)
        return h
    }
}
