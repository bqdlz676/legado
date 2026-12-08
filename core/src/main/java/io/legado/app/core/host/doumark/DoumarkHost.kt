package io.legado.app.core.host.doumark

/**
 * 句读标注宿主：把位置列表渲染成带标点文本，并给出可用标注点。
 * 为什么不用 StringBuilder 边插边算位置：插一次位置就整体后移，后续标注会漂；
 * 这里按原文位置升序遍历，一次拼装，位置始终对原文成立。
 * 适用条件：纯文本处理，标点固定为逗号与句号两种。
 */
class DoumarkHost {

    /**
     * 渲染入口：先拦空原文与空标注，越界位置先剔除再按原文位置升序一次拼装。
     * 位置按原文坐标排序后再插，不边插边改坐标，避免后插的标注把前序位置顶漂；越界件计入丢弃但不崩。
     */
    fun apply(input: DoumarkInput, mark: Char = MARK_COMMA): DoumarkResult {
        if (input.text.isEmpty()) {
            return DoumarkResult.Failed(CODE_EMPTY_TEXT, KEY_EMPTY_TEXT)
        }
        if (input.marks.isEmpty()) {
            return DoumarkResult.Empty(KEY_NO_MARK)
        }
        val points = mutableListOf<DoumarkPoint>()
        var dropped = 0
        for (raw in input.marks) {
            if (raw < 0 || raw > input.text.length) {
                dropped += 1
                continue
            }
            points.add(DoumarkPoint(raw, mark))
        }
        points.sortBy { it.pos }
        val sb = StringBuilder()
        var cursor = 0
        for (p in points) {
            if (p.pos > cursor) {
                sb.append(input.text, cursor, p.pos)
                cursor = p.pos
            }
            sb.append(p.mark)
        }
        if (cursor < input.text.length) {
            sb.append(input.text, cursor, input.text.length)
        }
        val text = sb.toString()
        if (dropped > 0) {
            return DoumarkResult.Degraded(text, points, dropped)
        }
        return DoumarkResult.Ready(text, points, points.size)
    }

    /** 移除某位置的标注，用于撤销；不存在时原样返回位置表。 */
    fun remove(marks: List<Int>, pos: Int): List<Int> {
        val out = mutableListOf<Int>()
        for (m in marks) {
            if (m != pos) out.add(m)
        }
        return out
    }

    /** 标注密度千分比：标注数 / 原文字数，用于判断标注是否过密。 */
    fun density(markCount: Int, charCount: Int): Int {
        if (charCount <= 0 || markCount < 0) return 0
        return markCount * 1000 / charCount
    }

    /** 预计渲染后长度：原文长度 + 有效标注数，用于预分配缓冲区与判断溢出。 */
    fun predictLength(textLen: Int, marks: List<Int>): Int {
        if (textLen < 0) return 0
        var valid = 0
        for (m in marks) {
            if (m in 0..textLen) valid += 1
        }
        return textLen + valid
    }

    /** 相邻过近的标注（间距小于 minGap）挑出来，供界面提示"标得太密"。 */
    fun crowdedPositions(marks: List<Int>, minGap: Int): List<Int> {
        if (marks.size < 2 || minGap <= 0) return emptyList()
        val sorted = marks.sorted()
        val out = mutableListOf<Int>()
        for (i in 1 until sorted.size) {
            if (sorted[i] - sorted[i - 1] < minGap) out.add(sorted[i])
        }
        return out
    }

    /** 最大标注位置，无标注给 -1，供界面把光标停在最后一处标注后。 */
    fun maxPos(marks: List<Int>): Int {
        var max = -1
        for (m in marks) {
            if (m > max) max = m
        }
        return max
    }

    companion object {
        const val MARK_COMMA = '，'
        const val MARK_PERIOD = '。'
        const val CODE_EMPTY_TEXT = 1
        const val KEY_EMPTY_TEXT = "dou.mark.empty_text"
        const val KEY_NO_MARK = "dou.mark.no_mark"
    }
}
