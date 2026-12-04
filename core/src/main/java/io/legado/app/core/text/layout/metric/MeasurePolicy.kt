package io.legado.app.core.text.layout.metric

/**
 * 统一字宽入口：逐码点累加；行首/行尾可注入避头尾挤压系数；
 * 空白与全角空格区别对待；自带极小禁则表（不置于行首/行尾），不引用兄弟排版包。
 *
 * 分工：本层只给宽与禁则判定，不做折行、不做悬挂；折行与禁则落位归既有 linebreak 包。
 */
class MeasurePolicy(
    private val measurer: GlyphMeasurer = GlyphMeasurer.Conservative,
    private val cache: WidthCache? = null,
    private val stats: MeasureStats = MeasureStats(),
) {

    /** 行首挤压系数：首字宽乘该系数；1f 不挤压。避头尾标点悬挂时由上层注入 <1 的值。 */
    var leadScale: Float = 1f

    /** 行尾挤压系数：末字宽乘该系数；1f 不挤压。 */
    var trailScale: Float = 1f

    // 不置于行首：闭标点、右括号、右引号（行首出现要回退或悬挂）。
    private val noStart: Set<Int> = setOf(
        0x2C, 0x2E, 0x3A, 0x3B, 0x3F, 0x21, 0x29, 0x5D, 0x7D, // ASCII 闭标点
        0x3001, 0x3002, 0x300B, 0x300D, 0x300F, 0x3011, 0x3015, // 中文闭标点/右括号
        0xFF01, 0xFF09, 0xFF0C, 0xFF0E, 0xFF1A, 0xFF1B, 0xFF1F, // 全角闭标点
        0x201D, 0x2019, // 右双/单引号
    )

    // 不置于行尾：开括号、左引号（行尾出现要回退或悬挂）。
    private val noEnd: Set<Int> = setOf(
        0x28, 0x5B, 0x7B, // ASCII 开括号
        0x300A, 0x300C, 0x300E, 0x3010, 0x3014, // 中文开括号/左引号
        0xFF08, // 全角左括号
        0x201C, 0x2018, // 左双/单引号
    )

    /** 该码点是否禁置于行首。 */
    fun isNoStart(codePoint: Int): Boolean = codePoint in noStart

    /** 该码点是否禁置于行尾。 */
    fun isNoEnd(codePoint: Int): Boolean = codePoint in noEnd

    /** 整段文本总宽；代理对计一个字位，组合附加符零宽附着基字。 */
    fun width(text: String, fontSize: Float): Float {
        stats.recordCall()
        if (text.isEmpty() || fontSize <= 0f) return 0f

        val hitsBefore = cache?.hits ?: 0
        val total = text.codePointCount(0, text.length)
        var totalWidth = 0f
        var index = 0
        val iterator = text.codePoints().iterator()
        while (iterator.hasNext()) {
            val codePoint = iterator.nextInt()
            var w = resolveWidth(codePoint, fontSize)
            if (index == 0 && leadScale != 1f) w *= leadScale
            if (index == total - 1 && trailScale != 1f) w *= trailScale
            stats.recordChar(w)
            totalWidth += w
            index++
        }

        val hitDelta = (cache?.hits ?: 0) - hitsBefore
        repeat(hitDelta) { stats.recordCacheHit() }
        if (measurer.isFallback) stats.noteFallback(total)
        return totalWidth
    }

    /** 命中缓存走缓存，未命中交表/测量器；缓存缺省时直连表口径。 */
    private fun resolveWidth(codePoint: Int, fontSize: Float): Float {
        val holder = cache ?: return CharWidth.widthOf(codePoint, fontSize, measurer)
        return holder.widthOf(codePoint, fontSize) { cp, size ->
            CharWidth.widthOf(cp, size, measurer)
        }
    }

    /** 只读统计视图，供上层回读命中率与兜底占比。 */
    fun stats(): MeasureStats = stats
}
