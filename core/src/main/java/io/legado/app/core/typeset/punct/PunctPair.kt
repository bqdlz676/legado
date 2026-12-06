package io.legado.app.core.typeset.punct

/**
 * 成对标点状态：配对成功 / 未闭合的开标点 / 孤悬闭标点 / 非成对字符。
 */
enum class PairState { MATCHED, UNCLOSED_OPEN, ORPHAN_CLOSE, NON_PAIR }

/**
 * 一对（或孤悬一件）成对标点的识别结果；未闭合时 [closeIndex] / [closeCode] 为 -1。
 * [index] 为开标点下标；孤悬闭标点时 [index] 为闭标点自身下标。
 */
data class PairHit(
    val index: Int,
    val closeIndex: Int,
    val openCode: Int,
    val closeCode: Int,
    val state: PairState,
)

/**
 * 成对引号 / 括号配对识别：栈式扫描码点流；未闭合按开标点处理，不抛错。
 *
 * 与 [PunctClass] 的分工：本件只回答「谁和谁配成一对」，开闭方向上的排版禁则归挤压层。
 */
object PunctPair {

    /** 开标点 → 对应闭标点。 */
    private val openToClose: Map<Int, Int> = mapOf(
        0x28 to 0x29,   // ( )
        0x5B to 0x5D,   // [ ]
        0x7B to 0x7D,   // { }
        0x201C to 0x201D, // “ ”
        0x2018 to 0x2019, // ‘ ’
        0x300C to 0x300D, // 「 」
        0x300E to 0x300F, // 『 』
        0x300A to 0x300B, // 《 》
        0x3010 to 0x3011, // 【 】
        0x3014 to 0x3015, // 〔 〕
        0xFF08 to 0xFF09, // （ ）
    )

    /** 闭标点 → 对应开标点。 */
    private val closeToOpen: Map<Int, Int> = openToClose.entries.associate { (k, v) -> v to k }

    /** 配对件；非配对返回 null。 */
    fun partner(codePoint: Int): Int? = openToClose[codePoint] ?: closeToOpen[codePoint]

    fun isOpen(codePoint: Int): Boolean = openToClose.containsKey(codePoint)

    fun isClose(codePoint: Int): Boolean = closeToOpen.containsKey(codePoint)

    /**
     * 扫描整串文本，逐件出识别回执：
     * - 配对成功：[PairState.MATCHED]，一条回执同时记录开 / 闭下标与码点；
     * - 读到尾仍未闭合：[PairState.UNCLOSED_OPEN]，闭下标与闭码点为 -1；
     * - 无开标点先遇到闭标点：[PairState.ORPHAN_CLOSE]；
     * - 非成对字符不入表。
     */
    fun analyze(text: String): List<PairHit> {
        val hits = mutableListOf<PairHit>()
        // 栈存开标点下标与码点；未闭合不抛异常，扫描结束统一落 UNCLOSED_OPEN。
        val stack = ArrayDeque<Pair<Int, Int>>()
        val points = text.codePoints().toArray()

        points.forEachIndexed { index, cp ->
            when {
                isOpen(cp) -> stack.addLast(index to cp)
                isClose(cp) -> {
                    val opener = stack.removeLastOrNull()
                    if (opener == null) {
                        hits += PairHit(index, -1, -1, cp, PairState.ORPHAN_CLOSE)
                    } else {
                        hits += PairHit(opener.first, index, opener.second, cp, PairState.MATCHED)
                    }
                }
                else -> Unit // 非成对字符不入表
            }
        }

        while (stack.isNotEmpty()) {
            val opener = stack.removeLast()
            hits += PairHit(opener.first, -1, opener.second, -1, PairState.UNCLOSED_OPEN)
        }

        return hits.sortedBy { it.index }
    }

    /**
     * 未闭合开标点的兜底分类：按开标点处理（避让行尾），与排版禁则口径一致。
     */
    fun fallbackKind(state: PairState): Kind = when (state) {
        PairState.UNCLOSED_OPEN -> Kind.OPEN
        PairState.ORPHAN_CLOSE -> Kind.CLOSE
        else -> Kind.OTHER
    }
}
