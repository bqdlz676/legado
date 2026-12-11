package io.legado.app.ui.book.read.ink

/**
 * 下标口径内核（W1-L1-1）：「不含端」为整条选区 → 高亮链的唯一规范。
 *
 * 口径裁决依据（下游三处一致，见基线）：
 *  - `InkSelectionDraft.length = end.offset - start.offset`（`InkSelectionModel.kt`）；
 *  - `InkHighlightCore.buildDraftHighlight` 要求 `end - start == bookText.length`；
 *  - `HighlightAnchor.reanchor` 以 `end - start == bookText.length` 为等长前置，
 *    回锚返回 `Anchor(start, start + bookText.length)`。
 *  三处都按「终点 = 末字后一位（不含端）」理解；核心件 `InkSelectionCore` 旧草稿
 *  把 `end` 写成「末字下标（含端）」，单字选区 `length = 0` 标不上高亮。
 *  本件把含端 ↔ 不含端的换算、夹取、摘录、空态判定抽成可测的纯函数内核，
 *  供宿主件统一收口，不再各处双向手写换算。
 *
 * 硬约束：纯 JVM，只依赖 `kotlin.*`；不引用 Compose / Android / 任何既有件；
 *  不使用非空断言、异常捕获或结果兜底捕获函数；落空一律返回 `null` / `""`，不抛业务异常。
 */
object InkSelectionPort {

    /**
     * 正文区间（章正文文本下标，含换行 / 空白）：[start] 含、[endExclusive] 不含。
     *
     * @param start 起点下标（0 起，含）。
     * @param endExclusive 终点下标（末字后一位，不含）。
     * @property length 区内字数（= endExclusive - start）。
     */
    data class BodySpan(
        val start: Int,
        val endExclusive: Int,
    ) {
        /** 区内字数（终点 - 起点），与下游 `length = end - start` 口径一致。 */
        val length: Int get() = endExclusive - start

        init {
            require(start in 0..endExclusive) {
                "BodySpan 需要 0 <= start <= endExclusive，实际 start=$start, endExclusive=$endExclusive"
            }
        }
    }

    /**
     * 核心件含端口径（`endInclusive` = 末字下标，含端）→ 不含端 [BodySpan]。
     *
     * 非法输入一律返回 `null`，不抛异常：起点为负、终点为负、逆向（起点 > 终点）、
     * 终点溢出 `Int` 边界。单字选区（`start == endInclusive`）合法，长度为 1。
     */
    fun fromInclusive(start: Int, endInclusive: Int): BodySpan? {
        if (start < 0 || endInclusive < 0) return null
        if (start > endInclusive) return null
        if (endInclusive == Int.MAX_VALUE) return null
        val endExclusive = endInclusive + 1
        if (endExclusive < start) return null
        return BodySpan(start, endExclusive)
    }

    /**
     * 不含端 [BodySpan] → 含端入参 `(start, endInclusive)`（拖入手柄换算用）。
     * 空区间（`length == 0`）退化为 `(start, start - 1)`，调用侧需自行判空态。
     */
    fun toInclusive(span: BodySpan): Pair<Int, Int> =
        span.start to (span.endExclusive - 1)

    /**
     * 把区间夹进 `[0, bodyLength]`；`bodyLength < 0` 返回 `null`。
     * 夹取后若起点已贴到文末，终点同步收回到起点（空区间，不抛异常）。
     */
    fun clamp(span: BodySpan, bodyLength: Int): BodySpan? {
        if (bodyLength < 0) return null
        val from = span.start.coerceIn(0, bodyLength)
        val to = span.endExclusive.coerceIn(from, bodyLength)
        return BodySpan(from, to)
    }

    /**
     * 取正文摘录（等价 `substring(start, endExclusive)`）；文本为空或端越界返回 `""`。
     * 不抛 `IndexOutOfBoundsException`：越界端先按 `[0, bodyText.length]` 夹取。
     */
    fun excerpt(bodyText: String, span: BodySpan): String {
        if (bodyText.isEmpty()) return ""
        val from = span.start.coerceIn(0, bodyText.length)
        val to = span.endExclusive.coerceIn(from, bodyText.length)
        return bodyText.substring(from, to)
    }

    /**
     * 区间是否退化：长度 <= 0（空区间）。纯下标判定，不读正文。
     * 需判定「全为空白 / 换行」时用 [isDegenerate] 的双参重载。
     */
    fun isDegenerate(span: BodySpan): Boolean = span.length <= 0

    /**
     * 区间是否退化：长度 <= 0，或摘录整段全为空白 / 换行（`isBlank`）。
     * 对应旧门禁 `hasHighlightableText` 的反面：纯空白 / 换行不构成可落库高亮。
     */
    fun isDegenerate(span: BodySpan, bodyText: String): Boolean =
        span.length <= 0 || excerpt(bodyText, span).isBlank()
}
