package io.legado.app.core.fontfallback.coverage

import io.legado.app.core.fontfallback.chain.FontCandidate

// 覆盖率评分：已覆盖码点次数 / 文本码点总次数，结果钳制在 0f..1f；空文本按完整覆盖回 1f。
object CoverageScore {

    fun score(font: FontCandidate, text: String): Float {
        val total = text.codePointCount(0, text.length)
        // 空文本没有缺失字形，按 1f 处理，避免除零与“空白即零覆盖”的错误语义。
        if (total == 0) return 1f
        var covered = 0
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (cp in font.coverage) covered++
            i += Character.charCount(cp)
        }
        val ratio = covered.toFloat() / total.toFloat()
        // 钳制到 [0,1]，防止浮点误差或异常计数把结果推出区间。
        return ratio.coerceIn(0f, 1f)
    }
}
