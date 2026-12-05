package io.legado.app.core.a2.xmlfrag2

/**
 * 片段解析画像只读快照。
 *
 * 为什么按形态分项计数：上层要对账「标签几个、属性几个、自闭合几个、
 * 未闭合与非法嵌套各几处」，混在一个标签总数里无法定位解析支路。
 *
 * @param rounds 解析轮次
 * @param tagCount 标签总数（开闭与自闭合混排）
 * @param attrCount 属性总数
 * @param textSegmentCount 文本段数
 * @param selfClosedCount 自闭合标签数
 * @param unclosedCount 文末未闭合标签数
 * @param illegalNestingCount 非法嵌套 / stray 闭合留痕条数
 * @param assumedCount 推定态标签数
 * @param clampedCount 钳制态标签数
 * @param invalidCount 非法态片段数
 */
data class XmlFrag2Stats2(
    val rounds: Int,
    val tagCount: Int,
    val attrCount: Int,
    val textSegmentCount: Int,
    val selfClosedCount: Int,
    val unclosedCount: Int,
    val illegalNestingCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: XmlFrag2Stats2 = XmlFrag2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            tagCount: Int,
            attrCount: Int,
            textSegmentCount: Int,
            selfClosedCount: Int,
            unclosedCount: Int,
            illegalNestingCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): XmlFrag2Stats2 = XmlFrag2Stats2(
            rounds = rounds,
            tagCount = tagCount,
            attrCount = attrCount,
            textSegmentCount = textSegmentCount,
            selfClosedCount = selfClosedCount,
            unclosedCount = unclosedCount,
            illegalNestingCount = illegalNestingCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：片段回执就地递增，取 [snapshot] 冻结一帧上报。
 */
class XmlFrag2Stats2Recorder {

    private var rounds = 0
    private var tagCount = 0
    private var attrCount = 0
    private var textSegmentCount = 0
    private var selfClosedCount = 0
    private var unclosedCount = 0
    private var illegalNestingCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一篇片段回执。 */
    fun recordResult(fragment: XmlFragFragment2) {
        rounds++
        tagCount += fragment.tags.size
        attrCount += fragment.tags.sumOf { it.attrs.size }
        textSegmentCount += fragment.textSegments.size
        selfClosedCount += fragment.tags.count { it.selfClosed }
        unclosedCount += fragment.unclosed.size
        illegalNestingCount += fragment.illegalNesting.size
        assumedCount += fragment.tags.count { it.mark == XmlFrag2Mark2.ASSUMED }
        clampedCount += fragment.tags.count { it.mark == XmlFrag2Mark2.CLAMPED }
        if (fragment.mark == XmlFrag2Mark2.INVALID) invalidCount++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): XmlFrag2Stats2 = XmlFrag2Stats2.snapshot(
        rounds = rounds,
        tagCount = tagCount,
        attrCount = attrCount,
        textSegmentCount = textSegmentCount,
        selfClosedCount = selfClosedCount,
        unclosedCount = unclosedCount,
        illegalNestingCount = illegalNestingCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
