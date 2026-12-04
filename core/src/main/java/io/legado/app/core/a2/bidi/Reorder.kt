package io.legado.app.core.a2.bidi

/**
 * 重排后在显示序上出现的一块：文本与其裁决归属方向。
 *
 * 为什么段与方向成对保留：上层渲染既要拿字符串，也要知道这块按强方向排在哪一侧；
 * 只回一串字符会把归属信息丢掉，渲染层就得二次猜方向。
 */
data class DisplaySegment(
    val text: String,
    val direction: Direction,
)

/**
 * 简化 UBA 重排结果：显示段序列、拼好的显示文本、观测到的最大嵌套层级与是否触发过深度钳制。
 */
data class Reordered(
    val segments: List<DisplaySegment>,
    val displayText: String,
    val maxDepth: Int,
    val clamped: Boolean,
)

/**
 * 双向重排：按层级把 RTL run 在段内反转，数字与标点按相邻强方向归属。
 *
 * 为什么不做完整 UBA 括号配对：完整 UBA 需要双向扫描镜像括号对、维护括号镜像栈与 BNN / EN / AN
 * 状态机；本内核面向古籍排印，正文括号以全角中文括号为主，括号配对缺失不影响主方向裁决，
 * 镜像括号表与嵌套配对留给排版引擎按需补，本层只做强方向切分与弱方向邻段归属，不背整套 Bidi
 * 规范的状态机。
 */
object BidiReorder {

    /** 嵌套层级上限：超出部分不再继续抬层，标 [Reordered.clamped]，防止病态输入把层级记账撑爆。 */
    private const val MAX_DEPTH = 16

    /** 弱方向（数字 / 中立 / 标点）归属：先取左侧强方向，取不到再取右侧，两侧都无则落主方向。 */
    private fun resolveWeak(runs: List<Run>, index: Int, base: Direction): Direction {
        for (left in index - 1 downTo 0) {
            val d = runs[left].direction
            if (d == Direction.LTR || d == Direction.RTL) return d
        }
        for (right in index + 1 until runs.size) {
            val d = runs[right].direction
            if (d == Direction.LTR || d == Direction.RTL) return d
        }
        return base
    }

    /** 段内码点反转：只反段内次序，不改码点本身；增补字符按码点切，不撕代理对。 */
    private fun reverseCodepoints(text: String): String {
        val cps = mutableListOf<Int>()
        var k = 0
        while (k < text.length) {
            val cp = text.codePointAt(k)
            cps.add(cp)
            k += Character.charCount(cp)
        }
        cps.reverse()
        val sb = StringBuilder(cps.size)
        cps.forEach { sb.appendCodePoint(it) }
        return sb.toString()
    }

    /**
     * 重排入口。空文本返回空段序列、空显示文本、零层级、未钳制。
     *
     * 层级口径：遇到 RTL 强字符抬一层，遇到 LTR 强字符压一层（不低于 0）；抬层请求超过
     * [MAX_DEPTH] 时记一次钳制，报表最大层级压在上限内。
     */
    fun reorder(text: String, baseDirection: Direction = Direction.LTR): Reordered {
        if (text.isEmpty()) {
            return Reordered(emptyList(), displayText = "", maxDepth = 0, clamped = false)
        }

        val runs = BidiRuns.split(text, baseDirection)
        val segments = mutableListOf<DisplaySegment>()
        var level = 0
        var rawMax = 0
        var clamped = false

        runs.forEachIndexed { index, run ->
            val resolved = if (run.direction.weakNeutral || run.direction == Direction.DIGIT) {
                resolveWeak(runs, index, baseDirection)
            } else {
                run.direction
            }
            val raw = text.substring(run.start, run.endExclusive)
            val segmentText = if (resolved == Direction.RTL) reverseCodepoints(raw) else raw
            segments.add(DisplaySegment(segmentText, resolved))
        }

        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            when (DirectionClassifier.directionOf(cp)) {
                Direction.RTL -> level++
                Direction.LTR -> level = (level - 1).coerceAtLeast(0)
                else -> Unit
            }
            if (level > rawMax) rawMax = level
            if (level > MAX_DEPTH) {
                clamped = true
                level = MAX_DEPTH
            }
            i += Character.charCount(cp)
        }

        val display = StringBuilder()
        segments.forEach { display.append(it.text) }
        return Reordered(
            segments = segments,
            displayText = display.toString(),
            maxDepth = rawMax.coerceAtMost(MAX_DEPTH),
            clamped = clamped,
        )
    }
}
