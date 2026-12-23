package io.legado.app.core.quote

import io.legado.app.core.quote.NestingReason.EMPTY_TEXT
import io.legado.app.core.quote.NestingResult.Balanced
import io.legado.app.core.quote.NestingResult.Rejected
import io.legado.app.core.quote.NestingResult.Unbalanced
import io.legado.app.core.quote.QuoteFamily.STRAIGHT_DOUBLE
import io.legado.app.core.quote.QuoteMarkKind.CLOSE
import io.legado.app.core.quote.QuoteMarkKind.OPEN

/**
 * 引文嵌套引号配对纯函数内核：逐码元扫描摘录文本，按家族配平开闭引号、记录层级，
 * 未闭合 / 错配走 [NestingResult.Unbalanced] 封闭出口；文本空落 [NestingResult.Rejected]。
 *
 * 为什么存在：分享卡 / 批注展示需要知道一段引文里引号套到第几层、是否配平；本件只出
 * 记号序列与配平结论，不算缩进像素、不判说话人（分工见 [QuoteNestingState] KDoc）。
 *
 * 〔口径冻结〕
 * - 支持家族：「」、『』、“”、‘’ 与直双引号 `"`；弯 / 直单引号 `'` 不纳入，避免与英文
 *   撇号混淆，该边界留待排版层按需扩家族枚举。
 * - 方向家族按栈顶家族是否一致配对；直双引号无方向，按出现次序在开 / 闭之间交替。
 * - 层级外层为 1，每深一层加一；实测层级超 [MAX_QUOTE_DEPTH] 时记号层级封顶到上限，
 *   同时置 `depthCapped`，`maxDepth` 仍回带实测最大层级。
 * - 校验顺序固定：空白闸 → 逐码元配对 → 收尾配平判定；同输入两次分析走同一分支、结果确定。
 * - 本件不读平台类型、不起线程、不写文件系统，纯 JVM 可被单测。
 */
object QuoteNestingBalancer {

    /**
     * 分析入口：空白闸 → 栈式配对 → 收尾配平判定 → 封装结论。
     *
     * @param text 待分析摘录文本
     */
    fun analyze(text: String): NestingResult {
        if (text.isBlank()) {
            return Rejected(
                EMPTY_TEXT,
                "引文文本为空或纯空白：无引号可分析",
            )
        }

        val spans = mutableListOf<QuoteMarkSpan>()
        val stack = ArrayDeque<Pair<QuoteFamily, Int>>()
        var maxDepth = 0
        var depthCapped = false
        var closeUnmatched = 0

        text.forEachIndexed { index, char ->
            if (char == '"') {
                val straightLevel = analyzeStraightDouble(index, stack, spans)
                if (straightLevel > MAX_QUOTE_DEPTH) depthCapped = true
                if (straightLevel > maxDepth) maxDepth = straightLevel
                return@forEachIndexed
            }
            val openFamily = QuoteFamily.fromOpen(char)
            if (openFamily != null) {
                val level = stack.size + 1
                if (level > MAX_QUOTE_DEPTH) depthCapped = true
                stack.addLast(openFamily to level)
                spans.add(
                    QuoteMarkSpan(
                        start = index,
                        end = index + 1,
                        family = openFamily,
                        kind = OPEN,
                        level = cappedLevel(level),
                    ),
                )
                if (level > maxDepth) maxDepth = level
                return@forEachIndexed
            }
            val closeFamily = QuoteFamily.fromClose(char)
            if (closeFamily != null) {
                if (stack.isNotEmpty() && stack.last().first == closeFamily) {
                    val openLevel = stack.removeLast().second
                    spans.add(
                        QuoteMarkSpan(
                            start = index,
                            end = index + 1,
                            family = closeFamily,
                            kind = CLOSE,
                            level = cappedLevel(openLevel),
                        ),
                    )
                } else {
                    closeUnmatched += 1
                }
            }
        }

        val openUnclosed = stack.size
        if (closeUnmatched > 0 || openUnclosed > 0) {
            val reasons = buildList {
                if (openUnclosed > 0) add("$openUnclosed 个开引号未闭合")
                if (closeUnmatched > 0) add("$closeUnmatched 个闭引号无匹配")
            }
            return Unbalanced(
                spans = spans,
                openUnclosed = openUnclosed,
                closeUnmatched = closeUnmatched,
                reason = "引号不配平：${reasons.joinToString("；")}",
            )
        }

        return Balanced(
            spans = spans,
            maxDepth = maxDepth,
            depthCapped = depthCapped,
        )
    }

    /**
     * 直双引号按栈顶家族交替：栈顶为直双引号则收口，否则新开一层；返回开层层级
     * （收口时返回其匹配开层层级），供外层记账最大深度与封顶标志。
     */
    private fun analyzeStraightDouble(
        index: Int,
        stack: ArrayDeque<Pair<QuoteFamily, Int>>,
        spans: MutableList<QuoteMarkSpan>,
    ): Int {
        if (stack.isNotEmpty() && stack.last().first == STRAIGHT_DOUBLE) {
            val openLevel = stack.removeLast().second
            spans.add(
                QuoteMarkSpan(
                    start = index,
                    end = index + 1,
                    family = STRAIGHT_DOUBLE,
                    kind = CLOSE,
                    level = cappedLevel(openLevel),
                ),
            )
            return openLevel
        }
        val level = stack.size + 1
        stack.addLast(STRAIGHT_DOUBLE to level)
        spans.add(
            QuoteMarkSpan(
                start = index,
                end = index + 1,
                family = STRAIGHT_DOUBLE,
                kind = OPEN,
                level = cappedLevel(level),
            ),
        )
        return level
    }

    /** 层级封顶：超过 [MAX_QUOTE_DEPTH] 的层级按上限落记录，避免缩进层级无限加深。 */
    private fun cappedLevel(level: Int): Int = level.coerceAtMost(MAX_QUOTE_DEPTH)
}
