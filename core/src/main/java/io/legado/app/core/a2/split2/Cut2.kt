package io.legado.app.core.a2.split2

/**
 * 段落边界与叠词消解辅助件（纯函数，不持状态、不读 IO）。
 *
 * 为什么把回退边界与去重叠从内核里拆出来：内核只负责趟次流程，边界搜索与相邻卷
 * 比对是可独立回归的小口径，单测可直接打到辅助件上，不必绕整趟切分。
 */
object Cut2 {

    /** 段落字数权重；空白段记 0，避免空格把卷顶出阈值。 */
    fun charCount(paragraph: String): Int = paragraph.trim().length

    /**
     * 在段落序列里找累计字数不超过 [maxChars] 的最后一个段落边界（段下标，含）。
     *
     * 为什么取“最后一个达标边界”：超阈值回退时应尽量装满一卷，切点越靠后卷越饱满；
     * 找不到任何达标段（首段即超长）返 -1，交内核走“整段保留 + CLAMPED”支路。
     */
    fun lastBoundaryUnder(paragraphs: List<String>, maxChars: Int): Int {
        var acc = 0
        var boundary = -1
        paragraphs.forEachIndexed { i, p ->
            acc += charCount(p)
            if (acc <= maxChars) boundary = i
        }
        return boundary
    }

    /**
     * 相邻两卷叠词消解：后卷开头若与前卷结尾逐段相同，裁掉后卷这一截。
     *
     * 保首口径：重复段只留在前一卷，后卷不复制；比对从前卷尾、后卷头向中间延展，
     * 命中几截裁几截。返回 (前卷段原样, 裁后后卷段, 裁掉段数)。
     */
    fun resolveOverlap(
        prev: List<String>,
        next: List<String>,
    ): Triple<List<String>, List<String>, Int> {
        var k = 0
        val maxK = minOf(prev.size, next.size)
        while (k < maxK && prev[prev.size - 1 - k] == next[k]) {
            k++
        }
        val trimmedNext = if (k == 0) next else next.drop(k)
        return Triple(prev, trimmedNext, k)
    }
}
