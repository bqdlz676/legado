package io.legado.app.core.compute.card

/**
 * 为什么需要它：既有排版规划只按字符数估算每行容量，不产出「逐行文本序列」；正文落卡前必须
 * 按字宽档位把摘录切成可直接绘制的换行（竖排则换列）序列，并处理首行缩进与行尾标点悬挂。
 * 本件只做纯数值切分，不依赖字体度量端口，不读平台 Paint。
 */

/** 书写方向：横排逐行；竖排逐列，列序（右起 / 左起）交给接线层。 */
enum class WrapMode {
    /** 横排：沿水平方向换行。 */
    Horizontal,

    /** 竖排：沿竖直方向换列，本件只出列内字符序列，不出列坐标。 */
    Vertical,
}

/**
 * 一行（或一列）换行结果（不可变）。
 * @property text 本行文本。
 * @property units 本行占用字宽单位合计；悬挂标点按 0 计。
 * @property isFirst 是否段落首行（首行需首行缩进）。
 * @property mode 本行书写方向（横排 / 竖排），随产物带出供接线层选用坐标口径。
 */
data class WrappedLine(
    val text: String,
    val units: Float,
    val isFirst: Boolean,
    val mode: WrapMode = WrapMode.Horizontal,
)

/** 文本切行 / 切列纯函数：字宽档位估算 + 首行缩进 + 标点悬挂。 */
object TextWrap {

    /** CJK 全角字宽单位。 */
    const val CJK_UNITS: Float = 1f

    /** 半角字符（拉丁字母、数字、半角符号、空格）字宽单位。 */
    const val HALF_UNITS: Float = 0.5f

    /** 首行缩进单位数（两个汉字身）。 */
    const val INDENT_UNITS: Float = 2f

    /** 行尾可悬挂标点：不计行宽，且不允许出现在行首。 */
    private val HANGING: Set<Char> = setOf(
        '，', '。', '、', '；', '：', '！', '？', '”', '’', '）', '》', '…', '—',
    )

    /** 单个字符的字宽单位；悬挂标点返回 0，全角 1.0，其余半角 0.5。 */
    fun charUnits(ch: Char): Float = when {
        ch in HANGING -> 0f
        ch.code > 0x2E7F -> CJK_UNITS
        else -> HALF_UNITS
    }

    /**
     * 把文本切成行（横排）或列（竖排）序列。
     * @param text 原始摘录文本；空白折叠后为空时返回空表。
     * @param capacityUnits 单行 / 单列可容字宽单位（须 > 0）。
     * @param indentFirst 是否对每段首行缩进 2 单位。
     * @param mode 书写方向；竖排切分口径一致，方向随每条结果带出。
     */
    fun wrap(
        text: String,
        capacityUnits: Float,
        indentFirst: Boolean = true,
        mode: WrapMode = WrapMode.Horizontal,
    ): List<WrappedLine> {
        if (text.isBlank() || capacityUnits <= 0f) return emptyList()
        val paragraphs = text.split('\n')
        val lines = mutableListOf<WrappedLine>()
        paragraphs.forEach { para ->
            if (para.isEmpty()) return@forEach
            val paraLineStart = lines.size
            var line = StringBuilder()
            var units = 0f
            var cap = capacityUnits - if (indentFirst) INDENT_UNITS else 0f
            var first = true
            for (ch in para) {
                val u = charUnits(ch)
                // 悬挂标点不得居行首：只回挂到同一段上一行尾，不跨段落挂靠。
                if (u == 0f && line.isEmpty() && lines.size > paraLineStart) {
                    val prev = lines.last()
                    lines[lines.lastIndex] = prev.copy(text = prev.text + ch)
                    continue
                }
                if (line.isNotEmpty() && units + u > cap) {
                    lines += WrappedLine(line.toString(), units, first, mode)
                    line = StringBuilder()
                    units = 0f
                    cap = capacityUnits
                    first = false
                }
                line.append(ch)
                units += u
            }
            if (line.isNotEmpty()) lines += WrappedLine(line.toString(), units, first, mode)
        }
        return lines
    }
}
