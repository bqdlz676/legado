package io.legado.app.core.a2.hash2

/**
 * 分段指纹与碰撞分组内核。
 *
 * 分段口径：按 segmentChars 字长顺序切段，段内单独散列；空输入整体标 ASSUMED；段长参数越界
 * 钳到合法值并标 CLAMPED。碰撞分组只收 size >= 2 的同指纹组，空 / 纯空白条目排除并留 INVALID 口径。
 *
 * 二阶考虑：分段指纹既服务整文去重，也服务局部段比对；段长钳制保证任何参数下都不抛越界下标，
 * 上层拿到的段数恒 >= 1（非空文本）。
 */
object Fingerprint2 {

    /**
     * 整文 + 分段指纹。
     * - segmentChars ≤ 0：钳为 1 字一段，标 CLAMPED。
     * - segmentChars > 文本长度：钳为文本长度，整文一段，标 CLAMPED。
     * - 空串 / 纯空白：返空袋，emptyInput = true，标 ASSUMED。
     */
    fun segment(text: String, segmentChars: Int): FingerprintBag2 {
        if (text.isBlank()) {
            return FingerprintBag2(whole = Fnv1a2.hash64(text), segments = emptyList(), emptyInput = true)
        }
        val len = text.length
        val clamped: Int
        val mark: Mark2
        when {
            segmentChars <= 0 -> { clamped = 1; mark = Mark2.CLAMPED }
            segmentChars > len -> { clamped = len; mark = Mark2.CLAMPED }
            else -> { clamped = segmentChars; mark = Mark2.PLAIN }
        }
        val segments = mutableListOf<SegmentFp2>()
        var index = 0
        var start = 0
        while (start < len) {
            val end = minOf(start + clamped, len)
            val piece = text.substring(start, end)
            segments.add(SegmentFp2(index, Fnv1a2.hash64(piece), mark))
            index++
            start = end
        }
        return FingerprintBag2(whole = Fnv1a2.hash64(text), segments = segments, emptyInput = false)
    }

    /**
     * 碰撞分组：按 FNV-1a 64 位指纹归并，仅返回 size >= 2 的组；组内成员保持原序，
     * 组间按指纹升序，保证同一批输入的分组顺序可复现。
     */
    fun collisionGroups(items: List<String>): List<CollisionGroup2> {
        val valid = items.filter { it.isNotBlank() }
        return valid.groupBy { Fnv1a2.hash64(it) }
            .filter { it.value.size >= 2 }
            .map { (fp, members) -> CollisionGroup2(fp, members) }
            .sortedBy { it.fingerprint }
    }

    /** 汉明距离：两个 64 位指纹对应位不同的位数；辅助相似度对照，不参与分组裁决。 */
    fun hammingDistance(a: Long, b: Long): Int = (a xor b).countOneBits()
}
