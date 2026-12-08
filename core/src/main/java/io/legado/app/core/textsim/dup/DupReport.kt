package io.legado.app.core.textsim.dup

object DupReport {

    // 逐行生成报告：章节号（1 基）+ 相似度两位小数 + 档位；固定两位小数，避免展示位数抖动
    fun describe(pairs: List<DupPair>): List<String> {
        return pairs.map { pair ->
            val verdict = DupVerdict.classify(pair)
            "第${pair.a + 1}章 ≈ 第${pair.b + 1}章 (${formatScore(pair.score)} $verdict)"
        }
    }

    // 保留两位小数：整数缩放四舍五入到百分位，规避浮点尾差导致位数不稳
    private fun formatScore(score: Float): String {
        val scaled = (score * 100f + 0.5f).toInt()
        val whole = scaled / 100
        val frac = scaled % 100
        return "$whole.${frac.toString().padStart(2, '0')}"
    }
}
