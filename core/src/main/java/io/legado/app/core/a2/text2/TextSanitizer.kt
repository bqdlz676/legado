package io.legado.app.core.a2.text2

/**
 * 清洗结果快照：清洗后文本、跳过码点数、是否截断、原始长度。
 *
 * 为什么原始长度随结果带出：截断要对账——上层能看出砍掉了多少字；只回清洗后文本
 * 就无法区分「原文就这么长」与「被截断到上限」。
 *
 * @param text 清洗后的文本（已折叠、归一、去非法码点、按上限截断）
 * @param skippedCount 被剔除的非法码点数
 * @param truncated 是否触发超长截断保护
 * @param originalLength 清洗前原始字符数
 */
data class CleanedText(
    val text: String,
    val skippedCount: Int,
    val truncated: Boolean,
    val originalLength: Int,
)

/**
 * 规范化封闭三态：assumed（无跳过无截断）/ clamped（跳过非法码点或触发截断）/
 * invalid（上限非法；带回退空文本）。
 *
 * 为什么三态穷尽：非法上限必须显式落 Invalid 并给兜底文本，禁止 null 兜底、
 * 禁止抛异常穿出去；上层 when 穷尽分支，漏分支编译期可见。
 */
sealed interface TextOutcome {

    /** 清洗完成：文本合法、未跳过码点、未触发截断。 */
    data class Assumed(val cleaned: CleanedText) : TextOutcome

    /** 跳过码点或截断保护生效：清洗结果仍给出，原因外露。 */
    data class Clamped(val cleaned: CleanedText, val reason: String) : TextOutcome

    /** 非法输入：原因加回退文本（空串），调用方走空版展示路径。 */
    data class Invalid(val reason: String, val fallbackText: String) : TextOutcome
}

/**
 * 文本规范化核心件：串起空白折叠、全半角、标点归一、非法码点剔除与截断保护；纯函数。
 *
 * 为什么流水线收口在一处：各步变换共享同一文本快照，跳过计数与截断标记要在同一帧
 * 对账；散到外层会出现「折完空白但没归标点」的半截口径。
 */
object TextSanitizer {

    /**
     * 对一段原文出规范化结论。
     *
     * 分支顺序：上限非负校验 → 空文本直出 → 折叠空白 → 全角转半角 → 标点归一 →
     * 去非法码点 → 按上限截断。有跳过或有截断落 Clamped，否则 Assumed。
     */
    fun normalize(raw: String, maxLength: Int): TextOutcome {
        if (maxLength < 0) {
            return TextOutcome.Invalid(
                reason = "截断上限为负值：$maxLength（须 ≥ 0）。",
                fallbackText = "",
            )
        }

        if (raw.isEmpty()) {
            return TextOutcome.Assumed(
                CleanedText(text = "", skippedCount = 0, truncated = false, originalLength = 0),
            )
        }

        val folded = WhitespaceFolder.foldSpaces(raw)
        val halfWidth = WhitespaceFolder.fullWidthToHalf(folded)
        val punctuated = WhitespaceFolder.normalizePunctuation(halfWidth)
        val stripped = WhitespaceFolder.stripIllegal(punctuated)

        var text = stripped.kept
        var truncated = false
        if (text.length > maxLength) {
            text = text.substring(0, maxLength)
            truncated = true
        }

        val cleaned = CleanedText(
            text = text,
            skippedCount = stripped.skipped,
            truncated = truncated,
            originalLength = raw.length,
        )

        val reasons = mutableListOf<String>()
        if (stripped.skipped > 0) reasons += "剔除非法码点 ${stripped.skipped} 个。"
        if (truncated) reasons += "超长截断到 $maxLength 字符。"

        return if (reasons.isEmpty()) {
            TextOutcome.Assumed(cleaned)
        } else {
            TextOutcome.Clamped(cleaned, reasons.joinToString("；"))
        }
    }
}
